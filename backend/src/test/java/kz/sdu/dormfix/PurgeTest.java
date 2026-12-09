package kz.sdu.dormfix;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Deleting finished requests for good: by selection, by age, what is removed with them, and who may do it. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class PurgeTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired MaintenanceRequestRepository requests;
    @Autowired TransactionTemplate tx;
    @Value("${app.uploads-dir:uploads}") String uploadsDir;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private String photo(String token) throws Exception {
        return json.readTree(mvc.perform(multipart("/api/uploads").file(new MockMultipartFile("files", "a.png", "image/png", PNG))
                .header("Authorization", token)).andReturn().getResponse().getContentAsString()).get(0).asText();
    }

    private Path onDisk(String url) {
        return Path.of(uploadsDir).toAbsolutePath().normalize().resolve(url.substring("/uploads/".length()));
    }

    private long newRequest(String student, String photoUrl) throws Exception {
        String photos = photoUrl == null ? "" : ",\"photoUrls\":[\"" + photoUrl + "\"]";
        String body = mvc.perform(post("/api/requests").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Radiator is cold\",\"category\":\"HEATING\",\"priority\":\"LOW\","
                                + "\"dorm\":\"A\",\"room\":\"101\"" + photos + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private ResultActions setStatus(String token, long id, String body) throws Exception {
        return mvc.perform(patch("/api/requests/" + id + "/status").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** A request that has been repaired and (when {@code confirm}) confirmed by the student. */
    private long finishedRequest(boolean confirm, String completionPhoto) throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        String admin = login("admin@sdu.edu.kz");
        String worker = login("alex.morgan@sdu.edu.kz");
        long id = newRequest(student, null);
        long workerId = 0;
        for (JsonNode w : json.readTree(mvc.perform(get("/api/workers").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString())) {
            for (JsonNode c : w.get("categories")) if (c.asText().equals("HEATING")) workerId = w.get("id").asLong();
        }
        mvc.perform(put("/api/requests/" + id + "/assignment").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"workerId\":" + workerId + "}"))
                .andExpect(status().isOk());
        setStatus(worker, id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        String photos = completionPhoto == null ? "" : ",\"photoUrls\":[\"" + completionPhoto + "\"]";
        setStatus(worker, id, "{\"status\":\"COMPLETED\",\"note\":\"Bled the radiator\"" + photos + "}").andExpect(status().isOk());
        if (confirm) {
            mvc.perform(post("/api/requests/" + id + "/confirm").header("Authorization", student)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":5,\"feedback\":\"Warm again\"}"))
                    .andExpect(status().isOk());
        }
        return id;
    }

    private ResultActions purge(String token, String body) throws Exception {
        return mvc.perform(post("/api/requests/purge").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private int count(String token, String body) throws Exception {
        return json.readTree(purge(token, body).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("count").asInt();
    }

    private void age(long id, int days) {
        tx.executeWithoutResult(t -> {
            var r = requests.findById(id).orElseThrow();
            r.setCompletedAt(Instant.now().minus(days, ChronoUnit.DAYS));
            requests.save(r);
        });
    }

    // ---------- deleting chosen requests ----------

    @Test
    void anAdministratorDeletesChosenFinishedRequestsForGood() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long confirmed = finishedRequest(true, null);
        long completed = finishedRequest(false, null);

        purge(admin, "{\"ids\":[" + confirmed + "," + completed + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.deleted").value(true));

        for (long id : new long[]{confirmed, completed}) {
            mvc.perform(get("/api/requests/" + id).header("Authorization", admin)).andExpect(status().isNotFound());
            mvc.perform(get("/api/requests/" + id + "/updates").header("Authorization", admin)).andExpect(status().isNotFound());
        }
        assertFalse(requests.existsById(confirmed));
    }

    @Test
    void aTrialRunOnlyCountsAndDeletesNothing() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long id = finishedRequest(true, null);

        purge(admin, "{\"ids\":[" + id + "],\"dryRun\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.deleted").value(false));
        mvc.perform(get("/api/requests/" + id).header("Authorization", admin)).andExpect(status().isOk());
    }

    @Test
    void aRequestThatIsNotFinishedCannotBeDeletedThisWay() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long open = newRequest(login("maya.chen@sdu.edu.kz"), null);
        long done = finishedRequest(true, null);

        purge(admin, "{\"ids\":[" + done + "," + open + "]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Only finished requests")));
        // nothing was deleted, not even the finished one listed before it
        mvc.perform(get("/api/requests/" + open).header("Authorization", admin)).andExpect(status().isOk());
        mvc.perform(get("/api/requests/" + done).header("Authorization", admin)).andExpect(status().isOk());
    }

    @Test
    void anUnknownRequestIsReportedAndNothingIsDeleted() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long done = finishedRequest(true, null);
        purge(admin, "{\"ids\":[" + done + ",999999]}").andExpect(status().isNotFound());
        mvc.perform(get("/api/requests/" + done).header("Authorization", admin)).andExpect(status().isOk());
    }

    // ---------- deleting by age ----------

    @Test
    void onlyRequestsFinishedLongEnoughAgoAreDeletedByAge() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long old = finishedRequest(true, null);
        long recent = finishedRequest(true, null);
        age(old, 40);

        purge(admin, "{\"olderThanDays\":30}").andExpect(status().isOk());

        mvc.perform(get("/api/requests/" + old).header("Authorization", admin)).andExpect(status().isNotFound());
        mvc.perform(get("/api/requests/" + recent).header("Authorization", admin)).andExpect(status().isOk());
    }

    @Test
    void awaitingConfirmationRequestsAreKeptUnlessAskedFor() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long waiting = finishedRequest(false, null);
        age(waiting, 40);

        int confirmedOnly = count(admin, "{\"olderThanDays\":30,\"dryRun\":true}");
        int withCompleted = count(admin, "{\"olderThanDays\":30,\"includeCompleted\":true,\"dryRun\":true}");
        assertTrue(withCompleted > confirmedOnly, "the completed request is counted only when asked for");

        purge(admin, "{\"olderThanDays\":30}").andExpect(status().isOk());
        mvc.perform(get("/api/requests/" + waiting).header("Authorization", admin)).andExpect(status().isOk());
        purge(admin, "{\"olderThanDays\":30,\"includeCompleted\":true}").andExpect(status().isOk());
        mvc.perform(get("/api/requests/" + waiting).header("Authorization", admin)).andExpect(status().isNotFound());
    }

    @Test
    void activeRequestsAreNeverDeletedByAge() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long open = newRequest(login("maya.chen@sdu.edu.kz"), null);
        tx.executeWithoutResult(t -> {
            var r = requests.findById(open).orElseThrow();
            r.setCompletedAt(Instant.now().minus(90, ChronoUnit.DAYS));
            requests.save(r);
        });
        purge(admin, "{\"olderThanDays\":0,\"includeCompleted\":true,\"dryRun\":true}").andExpect(status().isOk());
        purge(admin, "{\"olderThanDays\":30,\"includeCompleted\":true}").andExpect(status().isOk());
        mvc.perform(get("/api/requests/" + open).header("Authorization", admin)).andExpect(status().isOk());
    }

    // ---------- what is removed with a request ----------

    @Test
    void thePhotosOfADeletedRequestAreRemovedFromTheDisk() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        String worker = login("alex.morgan@sdu.edu.kz");
        String shot = photo(worker);
        assertTrue(Files.exists(onDisk(shot)), "the uploaded photo is on the disk");
        long id = finishedRequest(true, shot);

        purge(admin, "{\"ids\":[" + id + "]}").andExpect(status().isOk());

        assertFalse(Files.exists(onDisk(shot)), "the photo is gone together with the request");
    }

    @Test
    void aTrialRunKeepsThePhotos() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        String shot = photo(login("alex.morgan@sdu.edu.kz"));
        long id = finishedRequest(true, shot);
        purge(admin, "{\"ids\":[" + id + "],\"dryRun\":true}").andExpect(status().isOk());
        assertTrue(Files.exists(onDisk(shot)));
    }

    @Test
    void cancellingARequestAlsoRemovesItsPhoto() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        String shot = photo(student);
        long id = newRequest(student, shot);
        assertTrue(Files.exists(onDisk(shot)));

        mvc.perform(delete("/api/requests/" + id).header("Authorization", student)).andExpect(status().isNoContent());

        assertFalse(Files.exists(onDisk(shot)));
    }

    @Test
    void anAdministratorCanStillDeleteOneFinishedRequest() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long id = finishedRequest(true, null);
        mvc.perform(delete("/api/requests/" + id).header("Authorization", admin)).andExpect(status().isNoContent());
        mvc.perform(get("/api/requests/" + id).header("Authorization", admin)).andExpect(status().isNotFound());
    }

    // ---------- who may do it ----------

    @Test
    void studentsAndWorkersCannotDeleteFinishedRequestsInBulk() throws Exception {
        long id = finishedRequest(true, null);
        for (String email : new String[]{"maya.chen@sdu.edu.kz", "alex.morgan@sdu.edu.kz"}) {
            purge(login(email), "{\"ids\":[" + id + "]}").andExpect(status().isForbidden());
            purge(login(email), "{\"olderThanDays\":0}").andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/requests/" + id).header("Authorization", login("admin@sdu.edu.kz"))).andExpect(status().isOk());
    }

    @Test
    void aStudentStillCannotDeleteAFinishedRequestOfTheirOwn() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        long id = finishedRequest(true, null);
        mvc.perform(delete("/api/requests/" + id).header("Authorization", student)).andExpect(status().isBadRequest());
    }

    @Test
    void signingInIsRequired() throws Exception {
        mvc.perform(post("/api/requests/purge").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anEmptyBodyDeletesNothingUnexpected() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long recent = finishedRequest(true, null);
        // olderThanDays missing means "any age", so a finished request is counted: this is why the screen asks first
        assertTrue(count(admin, "{\"dryRun\":true}") >= 1);
        assertEquals(true, requests.existsById(recent));
    }
}
