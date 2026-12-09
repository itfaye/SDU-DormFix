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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Replacing a worker, the "Other" category with its handyman, and ratings that outlive deleted requests. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class WorkerReassignTest {

    static final String HANDYMAN = "marat.zhumabekov@sdu.edu.kz";
    static final String CLEANER = "aigerim.bekova@sdu.edu.kz";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private long idOf(String email) throws Exception {
        return json.readTree(mvc.perform(get("/api/auth/me").header("Authorization", login(email)))
                .andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private long request(String category) throws Exception {
        String body = mvc.perform(post("/api/requests").header("Authorization", login("maya.chen@sdu.edu.kz"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Something odd\",\"category\":\"" + category + "\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private ResultActions assign(long request, long worker) throws Exception {
        return mvc.perform(put("/api/requests/" + request + "/assignment").header("Authorization", login("admin@sdu.edu.kz"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"workerId\":" + worker + "}"));
    }

    private ResultActions setStatus(String who, long request, String body) throws Exception {
        return mvc.perform(patch("/api/requests/" + request + "/status").header("Authorization", login(who))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode stats() throws Exception {
        return json.readTree(mvc.perform(get("/api/admin/stats?days=365").header("Authorization", login("admin@sdu.edu.kz")))
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode workerStats(long id) throws Exception {
        for (JsonNode w : stats().get("workers")) if (w.get("id").asLong() == id) return w;
        throw new AssertionError("worker not in stats");
    }

    private void confirm(long request, int stars) throws Exception {
        mvc.perform(post("/api/requests/" + request + "/confirm").header("Authorization", login("maya.chen@sdu.edu.kz"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":" + stars + "}")).andExpect(status().isOk());
    }

    @Test
    void theHandymanExistsAndHandlesOther() throws Exception {
        boolean found = false;
        for (JsonNode w : json.readTree(mvc.perform(get("/api/workers").header("Authorization", login("admin@sdu.edu.kz")))
                .andReturn().getResponse().getContentAsString())) {
            if (w.get("id").asLong() == idOf(HANDYMAN)) {
                found = true;
                assertEquals("OTHER", w.get("categories").get(0).asText());
                assertTrue(w.get("specialty").asText().toLowerCase().contains("handyman"));
            }
        }
        assertTrue(found);
    }

    @Test
    void anySpecialistMayTakeOtherButNotAnotherCategory() throws Exception {
        long other = request("OTHER");
        assign(other, idOf("alex.morgan@sdu.edu.kz")).andExpect(status().isOk()); // a heating engineer takes "Other"
        long heating = request("HEATING");
        assign(heating, idOf(HANDYMAN)).andExpect(status().isBadRequest());
    }

    @Test
    void replacingTheWorkerSendsTheTaskBackToAssignedAndNotifiesBoth() throws Exception {
        long id = request("OTHER");
        long first = idOf(CLEANER), second = idOf(HANDYMAN);
        assign(id, first).andExpect(status().isOk());
        setStatus(CLEANER, id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        assign(id, second).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.worker.id").value(second));
        mvc.perform(get("/api/requests/" + id + "/updates").header("Authorization", login("admin@sdu.edu.kz")))
                .andExpect(jsonPath("$[?(@.text =~ /Worker changed.*/)]").isNotEmpty());
        // the first worker no longer sees it, the new one does
        mvc.perform(get("/api/requests/" + id).header("Authorization", login(CLEANER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/requests/" + id).header("Authorization", login(HANDYMAN))).andExpect(status().isOk());
    }

    @Test
    void theRatingGoesToTheWorkerWhoFinishedTheJobAndSurvivesDeletingTheRequest() throws Exception {
        long id = request("OTHER");
        long first = idOf(CLEANER), second = idOf(HANDYMAN);
        JsonNode beforeFirst = workerStats(first);
        long ratedBefore = stats().get("ratedCount").asLong();

        assign(id, first).andExpect(status().isOk());
        assign(id, second).andExpect(status().isOk());
        setStatus(HANDYMAN, id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        setStatus(HANDYMAN, id, "{\"status\":\"COMPLETED\",\"note\":\"Fixed the shelf\"}").andExpect(status().isOk());
        confirm(id, 4);

        assertEquals(ratedBefore + 1, stats().get("ratedCount").asLong());
        assertEquals(4.0, workerStats(second).get("avgRating").asDouble(), 0.001);
        assertEquals(beforeFirst.get("avgRating"), workerStats(first).get("avgRating"), "the replaced worker gets nothing");

        double avgAll = stats().get("avgRating").asDouble();
        mvc.perform(post("/api/requests/purge").header("Authorization", login("admin@sdu.edu.kz"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[" + id + "]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(get("/api/requests/" + id).header("Authorization", login("admin@sdu.edu.kz"))).andExpect(status().isNotFound());

        assertEquals(ratedBefore + 1, stats().get("ratedCount").asLong(), "deleting the request keeps the rating");
        assertEquals(4.0, workerStats(second).get("avgRating").asDouble(), 0.001);
        assertEquals(avgAll, stats().get("avgRating").asDouble(), 0.001);
    }

    @Test
    void reopeningARequestWithdrawsItsRating() throws Exception {
        long id = request("OTHER");
        long worker = idOf(HANDYMAN);
        long ratedBefore = stats().get("ratedCount").asLong();
        assign(id, worker).andExpect(status().isOk());
        setStatus(HANDYMAN, id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        setStatus(HANDYMAN, id, "{\"status\":\"COMPLETED\",\"note\":\"Done\"}").andExpect(status().isOk());
        confirm(id, 1);
        assertEquals(ratedBefore + 1, stats().get("ratedCount").asLong());
        setStatus("admin@sdu.edu.kz", id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        assertEquals(ratedBefore, stats().get("ratedCount").asLong());
    }

    @Test
    void activeRequestsCanNeverBePurged() throws Exception {
        long id = request("OTHER");
        mvc.perform(post("/api/requests/purge").header("Authorization", login("admin@sdu.edu.kz"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[" + id + "]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/requests/purge").header("Authorization", login("admin@sdu.edu.kz"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"olderThanDays\":0,\"includeCompleted\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/requests/" + id).header("Authorization", login("admin@sdu.edu.kz"))).andExpect(status().isOk());
    }
}
