package kz.sdu.dormfix;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.sdu.dormfix.moderation.AiClassifier;
import kz.sdu.dormfix.moderation.ModerationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chat moderation through the real API: word filter, AI level (replaced by a stand-in) and the admin log. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class ModerationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean AiClassifier ai;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private ResultActions chat(String token, String text) throws Exception {
        return mvc.perform(post("/api/chat").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(java.util.Map.of("text", text))));
    }

    private ResultActions direct(String token, String text) throws Exception {
        return mvc.perform(post("/api/messages").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(java.util.Map.of("text", text))));
    }

    private long newRequest(String token) throws Exception {
        String body = mvc.perform(post("/api/requests").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Radiator is cold\",\"category\":\"HEATING\",\"priority\":\"LOW\","
                                + "\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private JsonNode log(String adminToken) throws Exception {
        return json.readTree(mvc.perform(get("/api/admin/moderation").header("Authorization", adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static boolean logHas(JsonNode log, String text, String channel) {
        for (JsonNode e : log) {
            if (e.get("text").asText().equals(text) && e.get("channel").asText().equals(channel)) return true;
        }
        return false;
    }

    // ---------- word filter ----------

    @Test
    void anOrdinaryChatMessageIsSent() throws Exception {
        chat(login("maya.chen@sdu.edu.kz"), "Hello neighbours, is the kitchen free tonight?")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.text").value("Hello neighbours, is the kitchen free tonight?"));
    }

    @Test
    void anObsceneChatMessageIsRefusedAndNotSaved() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        String text = "ну ты и мудак, wf-test-1";
        chat(student, text)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(ModerationService.REFUSAL))
                .andExpect(jsonPath("$.fieldErrors.text").value(ModerationService.REFUSAL));
        mvc.perform(get("/api/chat").header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("wf-test-1"))));
    }

    @Test
    void disguisedWordsAreRefusedToo() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        for (String text : new String[]{"х*й", "f u c k", "п и з д е ц", "blyat", "xуй"}) {
            chat(student, text).andExpect(status().isBadRequest());
        }
    }

    @Test
    void everyRoleIsModerated() throws Exception {
        for (String email : new String[]{"maya.chen@sdu.edu.kz", "priya.nair@sdu.edu.kz", "admin@sdu.edu.kz"}) {
            chat(login(email), "fuck this").andExpect(status().isBadRequest());
        }
    }

    @Test
    void privateMessagesAreModerated() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        direct(student, "Hello, the radiator is cold").andExpect(status().isCreated());
        direct(student, "вы все пидоры, dm-test-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(ModerationService.REFUSAL));
        mvc.perform(get("/api/messages/thread").header("Authorization", student))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("dm-test-1"))));
    }

    @Test
    void theOfficeIsModeratedInThePrivateChatToo() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        String admin = login("admin@sdu.edu.kz");
        long studentId = json.readTree(mvc.perform(get("/api/auth/me").header("Authorization", student))
                .andReturn().getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/messages").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentId\":" + studentId + ",\"text\":\"shut up, you bitch\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void commentsOnARequestAreModerated() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        long id = newRequest(student);
        mvc.perform(post("/api/requests/" + id + "/updates").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Thank you, all fixed\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/requests/" + id + "/updates").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"это полная хуйня\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(ModerationService.REFUSAL));
        mvc.perform(get("/api/requests/" + id + "/updates").header("Authorization", student))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("хуйня"))));
    }

    // ---------- the office's view ----------

    @Test
    void administratorsSeeWhoWroteWhatAndWhere() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        String admin = login("admin@sdu.edu.kz");
        chat(student, "log-test: ты сука").andExpect(status().isBadRequest());
        direct(student, "log-test-dm: пиздец").andExpect(status().isBadRequest());

        JsonNode log = log(admin);
        org.junit.jupiter.api.Assertions.assertTrue(logHas(log, "log-test: ты сука", "CHAT"));
        org.junit.jupiter.api.Assertions.assertTrue(logHas(log, "log-test-dm: пиздец", "DIRECT"));
        JsonNode first = log.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("Maya Chen", first.get("userName").asText());
        org.junit.jupiter.api.Assertions.assertEquals("word filter", first.get("reason").asText());
        org.junit.jupiter.api.Assertions.assertEquals("A-214", first.get("userRoom").asText());
    }

    @Test
    void theNewestRefusalComesFirst() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        chat(student, "order-test-1 сука").andExpect(status().isBadRequest());
        chat(student, "order-test-2 сука").andExpect(status().isBadRequest());
        org.junit.jupiter.api.Assertions.assertEquals("order-test-2 сука", log(login("admin@sdu.edu.kz")).get(0).get("text").asText());
    }

    @Test
    void onlyAdministratorsCanReadTheLog() throws Exception {
        mvc.perform(get("/api/admin/moderation").header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/moderation").header("Authorization", login("priya.nair@sdu.edu.kz")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/moderation")).andExpect(status().isUnauthorized());
    }

    // ---------- AI level ----------

    @Test
    void theAiLevelCatchesWhatTheWordListCannot() throws Exception {
        when(ai.available()).thenReturn(true);
        when(ai.blockReason("you are a worthless loser, ai-test-1")).thenReturn(Optional.of("insult"));
        String student = login("maya.chen@sdu.edu.kz");

        chat(student, "you are a worthless loser, ai-test-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(ModerationService.REFUSAL));
        JsonNode log = log(login("admin@sdu.edu.kz"));
        org.junit.jupiter.api.Assertions.assertEquals("AI: insult", log.get(0).get("reason").asText());
    }

    @Test
    void theAiLevelLetsFriendlyMessagesThrough() throws Exception {
        when(ai.available()).thenReturn(true);
        when(ai.blockReason(anyString())).thenReturn(Optional.empty());
        chat(login("maya.chen@sdu.edu.kz"), "The heating is terrible today, please help").andExpect(status().isCreated());
        verify(ai).blockReason("The heating is terrible today, please help");
    }

    @Test
    void theAiIsNotAskedAboutAMessageTheWordFilterAlreadyRefused() throws Exception {
        when(ai.available()).thenReturn(true);
        chat(login("maya.chen@sdu.edu.kz"), "fuck you").andExpect(status().isBadRequest());
        verify(ai, never()).blockReason(anyString());
    }

    @Test
    void withoutAnApiKeyOnlyTheWordFilterWorks() throws Exception {
        when(ai.available()).thenReturn(false);
        chat(login("maya.chen@sdu.edu.kz"), "you are a worthless loser").andExpect(status().isCreated());
        verify(ai, never()).blockReason(anyString());
    }

    @Test
    void ifTheAiServiceFailsTheChatKeepsWorking() throws Exception {
        when(ai.available()).thenReturn(true);
        when(ai.blockReason(anyString())).thenThrow(new RuntimeException("service unavailable"));
        chat(login("maya.chen@sdu.edu.kz"), "Is anybody at the gym?").andExpect(status().isCreated());
    }

    @Test
    void theAiLevelAlsoGuardsPrivateMessagesAndComments() throws Exception {
        when(ai.available()).thenReturn(true);
        when(ai.blockReason("you people are useless idiots")).thenReturn(Optional.of("insult"));
        String student = login("maya.chen@sdu.edu.kz");

        direct(student, "you people are useless idiots").andExpect(status().isBadRequest());
        long id = newRequest(student);
        mvc.perform(post("/api/requests/" + id + "/updates").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"you people are useless idiots\"}"))
                .andExpect(status().isBadRequest());
    }
}
