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

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Acceptance checks for the user stories that had no dedicated test: role sign-in (US3, US12), categories (US6),
 * who sees which requests (US8, US9, US14, US15, US18), priority (US10) and notifications (US23, US24).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class StoryChecksTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private JsonNode signIn(String email) throws Exception {
        return json.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private String login(String email) throws Exception { return "Bearer " + signIn(email).get("token").asText(); }

    private String student() throws Exception {
        String email = "st" + UUID.randomUUID().toString().substring(0, 8) + "@sdu.edu.kz";
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Story Student\",\"email\":\"" + email + "\",\"password\":\"secret-pass-1\","
                                + "\"dorm\":\"A\",\"room\":\"205\",\"gender\":\"FEMALE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private long request(String token, String extra) throws Exception {
        return json.readTree(mvc.perform(post("/api/requests").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Story request\",\"category\":\"OTHER\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"205\"" + extra + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private boolean has(JsonNode list, long id) {
        for (JsonNode r : list) if (r.get("id").asLong() == id) return true;
        return false;
    }

    private JsonNode list(String token) throws Exception {
        return json.readTree(mvc.perform(get("/api/requests").header("Authorization", token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    @Test
    void administratorsAndWorkersSignInWithTheirOwnRole() throws Exception {
        assertEquals("ADMIN", signIn("admin@sdu.edu.kz").get("user").get("role").asText());
        assertEquals("WORKER", signIn("priya.nair@sdu.edu.kz").get("user").get("role").asText());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"priya.nair@sdu.edu.kz\",\"password\":\"wrong-password\"}")).andExpect(status().isUnauthorized());
        // a worker has no access to the administrator's pages
        mvc.perform(get("/api/admin/stats").header("Authorization", login("priya.nair@sdu.edu.kz"))).andExpect(status().isForbidden());
    }

    @Test
    void everyCategoryIsListedWithItsWorker() throws Exception {
        mvc.perform(get("/api/categories").header("Authorization", student()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[?(@.id=='PLUMBING')].worker.fullName").isNotEmpty());
    }

    @Test
    void eachRoleSeesTheRightRequests() throws Exception {
        String owner = student();
        String other = student();
        long id = request(owner, "");
        assertTrue(has(list(owner), id), "the student sees their own request in the history");
        assertFalse(has(list(other), id), "another student does not");
        assertTrue(has(list(login("admin@sdu.edu.kz")), id), "the administrator sees every request");
        // a worker sees tasks assigned to them, with the details needed, and nothing else
        long marat = signIn("marat.zhumabekov@sdu.edu.kz").get("user").get("id").asLong();
        String admin = login("admin@sdu.edu.kz");
        assertFalse(has(list(login("marat.zhumabekov@sdu.edu.kz")), id));
        mvc.perform(put("/api/requests/" + id + "/assignment").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"workerId\":" + marat + ",\"priority\":\"URGENT\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.priority").value("URGENT"));
        JsonNode mine = list(login("marat.zhumabekov@sdu.edu.kz"));
        assertTrue(has(mine, id));
        mvc.perform(get("/api/requests/" + id).header("Authorization", login("marat.zhumabekov@sdu.edu.kz")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dorm").value("A")).andExpect(jsonPath("$.room").value("205"))
                .andExpect(jsonPath("$.reporterName").value("Story Student"));
        mvc.perform(get("/api/requests/" + id).header("Authorization", login("daniel.kim@sdu.edu.kz"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/requests/" + id).header("Authorization", other)).andExpect(status().isNotFound());
    }

    @Test
    void theStudentAndTheWorkerAreToldAboutProgress() throws Exception {
        String owner = student();
        long marat = signIn("marat.zhumabekov@sdu.edu.kz").get("user").get("id").asLong();
        String workerToken = login("marat.zhumabekov@sdu.edu.kz");
        long id = request(owner, "");
        mvc.perform(put("/api/requests/" + id + "/assignment").header("Authorization", login("admin@sdu.edu.kz")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"workerId\":" + marat + "}")).andExpect(status().isOk());
        String worker = mvc.perform(get("/api/notifications").header("Authorization", workerToken)).andReturn().getResponse().getContentAsString();
        assertTrue(worker.contains("New task assigned"), "the worker is told about the new task");
        assertTrue(mvc.perform(get("/api/notifications").header("Authorization", owner)).andReturn().getResponse().getContentAsString().contains("Specialist assigned"));
        mvc.perform(patch("/api/requests/" + id + "/status").header("Authorization", workerToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_PROGRESS\"}")).andExpect(status().isOk());
        assertTrue(mvc.perform(get("/api/notifications").header("Authorization", owner)).andReturn().getResponse().getContentAsString().contains("Repair started"));
        mvc.perform(get("/api/notifications/unread-count").header("Authorization", owner)).andExpect(status().isOk());
    }
}
