package kz.sdu.dormfix;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** One chat per dormitory block, and the rules of moving: women live in A and B, men in C and D. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class BlockChatTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private String admin() throws Exception { return login("admin@sdu.edu.kz", "password123"); }

    /** Registers a student and returns the token. */
    private String student(String dorm, String gender) throws Exception {
        String email = "bc" + UUID.randomUUID().toString().substring(0, 8) + "@sdu.edu.kz";
        String g = gender == null ? "" : ",\"gender\":\"" + gender + "\"";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Block Tester\",\"email\":\"" + email + "\",\"password\":\"Tr0ub4dor&Zebra\","
                                + "\"dorm\":\"" + dorm + "\",\"room\":\"105\"" + g + "}"))
                .andExpect(status().isCreated());
        return login(email, "Tr0ub4dor&Zebra");
    }

    private ResultActions say(String token, String dorm, String text) throws Exception {
        String d = dorm == null ? "" : ",\"dorm\":\"" + dorm + "\"";
        return mvc.perform(post("/api/chat").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"" + text + "\"" + d + "}"));
    }

    // ---------- chats ----------

    @Test
    void aStudentTalksInTheChatOfTheirOwnBlockOnly() throws Exception {
        String ann = student("A", "FEMALE");
        String text = "Laundry is free " + UUID.randomUUID();
        say(ann, null, text).andExpect(status().isCreated()).andExpect(jsonPath("$.dorm").value("A"));

        mvc.perform(get("/api/chat").header("Authorization", ann)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.text=='" + text + "')]").isNotEmpty());
        // someone in block B does not see it
        String bea = student("B", "FEMALE");
        mvc.perform(get("/api/chat").header("Authorization", bea))
                .andExpect(jsonPath("$[?(@.text=='" + text + "')]").isEmpty());
    }

    @Test
    void aStudentCannotReadOrWriteInAnotherBlock() throws Exception {
        String ann = student("A", "FEMALE");
        mvc.perform(get("/api/chat?dorm=C").header("Authorization", ann)).andExpect(status().isForbidden());
        say(ann, "C", "hello").andExpect(status().isForbidden());
        say(ann, "a", "hello again").andExpect(status().isCreated());
    }

    @Test
    void staffChooseTheBlockAndMustNameIt() throws Exception {
        String admin = admin();
        mvc.perform(get("/api/chat").header("Authorization", admin)).andExpect(status().isBadRequest());
        say(admin, null, "no block").andExpect(status().isBadRequest());
        say(admin, "D", "Notice for block D").andExpect(status().isCreated());
        mvc.perform(get("/api/chat?dorm=D").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.text=='Notice for block D')]").isNotEmpty());
        mvc.perform(get("/api/chat?dorm=Z").header("Authorization", admin)).andExpect(status().isBadRequest());
        String worker = login("alex.morgan@sdu.edu.kz", "password123");
        mvc.perform(get("/api/chat?dorm=D").header("Authorization", worker)).andExpect(status().isOk());
    }

    @Test
    void moderationAppliesInEveryBlockChat() throws Exception {
        say(student("C", "MALE"), null, "ты сука").andExpect(status().isBadRequest());
    }

    // ---------- registration ----------

    @Test
    void womenRegisterInABlocksAndMenInCD() throws Exception {
        student("B", "FEMALE");
        student("D", "MALE");
        String email = "bc" + UUID.randomUUID().toString().substring(0, 8) + "@sdu.edu.kz";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Wrong Block\",\"email\":\"" + email + "\",\"password\":\"Tr0ub4dor&Zebra\","
                                + "\"dorm\":\"C\",\"room\":\"105\",\"gender\":\"FEMALE\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.dorm").exists());
    }

    @Test
    void withoutAGenderTheBlockDecidesIt() throws Exception {
        String token = student("D", null);
        mvc.perform(get("/api/auth/me").header("Authorization", token)).andExpect(jsonPath("$.gender").value("MALE"));
    }

    // ---------- moving ----------

    private ResultActions move(String token, String dorm, String room) throws Exception {
        return mvc.perform(post("/api/room-change").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dorm\":\"" + dorm + "\",\"room\":\"" + room + "\"}"));
    }

    @Test
    void movingNeedsApprovalAndKeepsToTheStudentsBlocks() throws Exception {
        String ann = student("A", "FEMALE");
        move(ann, "C", "110").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.dorm").exists());
        move(ann, "A", "105").andExpect(status().isBadRequest());
        String id = json.readTree(move(ann, "B", "110").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")).andReturn().getResponse().getContentAsString()).get("id").asText();
        move(ann, "B", "111").andExpect(status().isConflict());

        // nothing changed yet
        mvc.perform(get("/api/auth/me").header("Authorization", ann)).andExpect(jsonPath("$.dorm").value("A"));

        mvc.perform(post("/api/admin/room-changes/" + id + "/approve").header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(get("/api/auth/me").header("Authorization", ann))
                .andExpect(jsonPath("$.dorm").value("B")).andExpect(jsonPath("$.room").value("110"));
        // and the chat follows the new block
        say(ann, null, "Now in B " + UUID.randomUUID()).andExpect(jsonPath("$.dorm").value("B"));
        mvc.perform(post("/api/admin/room-changes/" + id + "/approve").header("Authorization", admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theOfficeCanDeclineAndTheStudentCanWithdraw() throws Exception {
        String ben = student("C", "MALE");
        String id = json.readTree(move(ben, "D", "120").andReturn().getResponse().getContentAsString()).get("id").asText();
        mvc.perform(post("/api/admin/room-changes/" + id + "/reject").header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(get("/api/auth/me").header("Authorization", ben)).andExpect(jsonPath("$.dorm").value("C"));

        String second = json.readTree(move(ben, "D", "121").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
        mvc.perform(delete("/api/room-change/" + second).header("Authorization", ben)).andExpect(status().isNoContent());
        move(ben, "D", "122").andExpect(status().isCreated());
    }

    @Test
    void theProfileCannotMoveAStudentDirectly() throws Exception {
        String ann = student("A", "FEMALE");
        mvc.perform(put("/api/auth/profile").header("Authorization", ann).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Block Tester\",\"dorm\":\"B\",\"room\":\"105\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/auth/profile").header("Authorization", ann).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"New Name\",\"dorm\":\"A\",\"room\":\"105\",\"phone\":\"+7 701 555 0214\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("New Name"));
    }

    @Test
    void onlyStudentsAskAndOnlyAdministratorsDecide() throws Exception {
        String ann = student("A", "FEMALE");
        mvc.perform(get("/api/admin/room-changes").header("Authorization", ann)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/room-changes/1/approve").header("Authorization", ann)).andExpect(status().isForbidden());
        mvc.perform(get("/api/room-change").header("Authorization", admin())).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/room-changes").header("Authorization", admin())).andExpect(status().isOk());
    }
}
