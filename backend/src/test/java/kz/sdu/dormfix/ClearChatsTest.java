package kz.sdu.dormfix;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Clearing chats: who may delete what, and that "clear all" touches only the chat it names. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class ClearChatsTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private String admin() throws Exception { return login("admin@sdu.edu.kz"); }

    private long say(String token, String dorm, String text) throws Exception {
        return json.readTree(mvc.perform(post("/api/chat").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"" + text + "\",\"dorm\":\"" + dorm + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private ResultActions clear(String url, String token, String body) throws Exception {
        return mvc.perform(post(url).header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private int countIn(String dorm, String token) throws Exception {
        return json.readTree(mvc.perform(get("/api/chat?dorm=" + dorm).header("Authorization", token))
                .andReturn().getResponse().getContentAsString()).size();
    }

    // ---------- block chat ----------

    @Test
    void anAdministratorDeletesChosenMessagesOfABlockChat() throws Exception {
        String admin = admin();
        long keep = say(admin, "C", "keep " + UUID.randomUUID());
        long gone = say(admin, "C", "remove " + UUID.randomUUID());
        clear("/api/chat/clear", admin, "{\"dorm\":\"C\",\"ids\":[" + gone + "]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(get("/api/chat?dorm=C").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id==" + gone + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.id==" + keep + ")]").isNotEmpty());
    }

    @Test
    void clearingOneBlockLeavesTheOthersAlone() throws Exception {
        String admin = admin();
        say(admin, "A", "in A " + UUID.randomUUID());
        say(admin, "D", "in D " + UUID.randomUUID());
        clear("/api/chat/clear", admin, "{\"dorm\":\"A\",\"all\":true}").andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(0, countIn("A", admin));
        org.junit.jupiter.api.Assertions.assertTrue(countIn("D", admin) > 0);
    }

    @Test
    void ageNamedBlockIsEnoughToCheckIdsBelongToIt() throws Exception {
        String admin = admin();
        long inB = say(admin, "B", "b " + UUID.randomUUID());
        clear("/api/chat/clear", admin, "{\"dorm\":\"A\",\"ids\":[" + inB + "]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
        org.junit.jupiter.api.Assertions.assertTrue(countIn("B", admin) > 0);
    }

    @Test
    void aStudentDeletesOnlyTheirOwnMessage() throws Exception {
        String maya = login("maya.chen@sdu.edu.kz");
        String admin = admin();
        long mine = say(maya, "A", "mine " + UUID.randomUUID());
        long theirs = say(admin, "A", "official " + UUID.randomUUID());
        mvc.perform(delete("/api/chat/" + theirs).header("Authorization", maya)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/chat/" + mine).header("Authorization", maya)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/chat/" + theirs).header("Authorization", admin)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/chat/" + theirs).header("Authorization", admin)).andExpect(status().isNotFound());
    }

    @Test
    void onlyAdministratorsClearChats() throws Exception {
        String maya = login("maya.chen@sdu.edu.kz");
        String worker = login("alex.morgan@sdu.edu.kz");
        for (String t : new String[]{maya, worker}) {
            clear("/api/chat/clear", t, "{\"dorm\":\"A\",\"all\":true}").andExpect(status().isForbidden());
            clear("/api/messages/delete", t, "{\"studentId\":1,\"all\":true}").andExpect(status().isForbidden());
            clear("/api/admin/moderation/delete", t, "{\"all\":true}").andExpect(status().isForbidden());
        }
    }

    // ---------- private messages ----------

    @Test
    void anAdministratorClearsAPrivateConversation() throws Exception {
        String maya = login("maya.chen@sdu.edu.kz");
        String admin = admin();
        long studentId = json.readTree(mvc.perform(get("/api/auth/me").header("Authorization", maya))
                .andReturn().getResponse().getContentAsString()).get("id").asLong();
        long one = json.readTree(mvc.perform(post("/api/messages").header("Authorization", maya).contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"first " + UUID.randomUUID() + "\"}")).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/messages").header("Authorization", maya).contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"second\"}")).andExpect(status().isCreated());

        clear("/api/messages/delete", admin, "{\"studentId\":" + studentId + ",\"ids\":[" + one + "]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        clear("/api/messages/delete", admin, "{\"studentId\":" + studentId + ",\"all\":true}").andExpect(status().isOk());
        mvc.perform(get("/api/messages/thread?studentId=" + studentId).header("Authorization", admin))
                .andExpect(jsonPath("$.messages").isEmpty());
        clear("/api/messages/delete", admin, "{\"all\":true}").andExpect(status().isBadRequest());
    }

    // ---------- moderation log ----------

    @Test
    void theModerationLogCanBeClearedInPartOrCompletely() throws Exception {
        String maya = login("maya.chen@sdu.edu.kz");
        String admin = admin();
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/chat").header("Authorization", maya).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"text\":\"ты сука\"}")).andExpect(status().isBadRequest());
        }
        JsonNode log = json.readTree(mvc.perform(get("/api/admin/moderation").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString());
        long first = log.get(0).get("id").asLong();
        clear("/api/admin/moderation/delete", admin, "{\"ids\":[" + first + "]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(get("/api/admin/moderation").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id==" + first + ")]").isEmpty());
        clear("/api/admin/moderation/delete", admin, "{\"all\":true}").andExpect(status().isOk());
        mvc.perform(get("/api/admin/moderation").header("Authorization", admin)).andExpect(jsonPath("$").isEmpty());
    }

    // ---------- comments ----------

    @Test
    void anAdministratorDeletesACommentButNotAStatusStep() throws Exception {
        String maya = login("maya.chen@sdu.edu.kz");
        String admin = admin();
        long req = json.readTree(mvc.perform(post("/api/requests").header("Authorization", maya).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Tap\",\"category\":\"PLUMBING\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        long comment = json.readTree(mvc.perform(post("/api/requests/" + req + "/updates").header("Authorization", maya)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Still dripping\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        long step = 0;
        for (JsonNode u : json.readTree(mvc.perform(get("/api/requests/" + req + "/updates").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString())) {
            if (!"COMMENT".equals(u.get("type").asText())) step = u.get("id").asLong();
        }
        mvc.perform(delete("/api/requests/" + req + "/updates/" + comment).header("Authorization", maya)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/requests/" + req + "/updates/" + step).header("Authorization", admin)).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/requests/" + req + "/updates/" + comment).header("Authorization", admin)).andExpect(status().isNoContent());
        mvc.perform(get("/api/requests/" + req + "/updates").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id==" + comment + ")]").isEmpty());
    }
}
