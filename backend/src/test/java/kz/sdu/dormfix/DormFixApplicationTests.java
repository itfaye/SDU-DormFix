package kz.sdu.dormfix;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** End-to-end API checks on the in-memory H2 database with demo data. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class DormFixApplicationTests {

    @Autowired MockMvc mvc;
    @org.springframework.boot.test.mock.mockito.MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;
    @Autowired kz.sdu.dormfix.repository.UserRepository users;
    @Autowired kz.sdu.dormfix.repository.PasswordResetTokenRepository resetTokens;
    @Autowired ObjectMapper json;

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    @Test
    void rejectsRequestsWithoutToken() throws Exception {
        mvc.perform(get("/api/requests")).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsWrongPassword() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"maya.chen@sdu.edu.kz\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentCannotOpenAdminEndpoints() throws Exception {
        mvc.perform(get("/api/admin/stats").header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(status().isForbidden());
    }

    @Test
    void sameSlotCannotBeBookedTwice() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        JsonNode categories = json.readTree(mvc.perform(get("/api/categories").header("Authorization", student))
                .andReturn().getResponse().getContentAsString());
        long workerId = 0;
        for (JsonNode c : categories) {
            if (c.get("id").asText().equals("DOORS")) workerId = c.get("worker").get("id").asLong();
        }
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Almaty")).plusDays(3);
        String body = "{\"title\":\"Door lock is broken\",\"category\":\"DOORS\",\"priority\":\"HIGH\","
                + "\"dorm\":\"A\",\"room\":\"214\",\"workerId\":" + workerId
                + ",\"visitDate\":\"" + date + "\",\"visitHour\":16}";

        mvc.perform(post("/api/requests").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ASSIGNED"));

        mvc.perform(post("/api/requests").header("Authorization", login("lina.park@sdu.edu.kz"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void workerMovesRequestThroughWorkflow() throws Exception {
        String worker = login("timur.abenov@sdu.edu.kz");
        JsonNode tasks = json.readTree(mvc.perform(get("/api/requests").header("Authorization", worker))
                .andReturn().getResponse().getContentAsString());
        long id = tasks.get(0).get("id").asLong();

        mvc.perform(patch("/api/requests/" + id + "/status").header("Authorization", worker)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        // a worker can't jump straight to CONFIRMED
        mvc.perform(patch("/api/requests/" + id + "/status").header("Authorization", worker)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingPhotoIsNotFoundNotServerError() throws Exception {
        mvc.perform(get("/uploads/does-not-exist.jpg")).andExpect(status().isNotFound());
    }

    @Test
    void unknownApiPathIsNotFound() throws Exception {
        mvc.perform(get("/api/does-not-exist").header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(status().isNotFound());
    }

    @Test
    void wrongHttpMethodIsMethodNotAllowed() throws Exception {
        mvc.perform(get("/api/auth/login")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void missingRequiredQueryParameterIsBadRequest() throws Exception {
        mvc.perform(get("/api/workers/2/slots").header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void viteOnAnyLocalPortMayCallTheApi() throws Exception {
        mvc.perform(options("/api/auth/login")
                        .header("Origin", "http://localhost:5174")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5174"));
    }

    @Test
    void foreignOriginIsRejected() throws Exception {
        mvc.perform(options("/api/auth/login")
                        .header("Origin", "http://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    // ---------- uploads ----------

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Test
    void realImageIsAccepted() throws Exception {
        mvc.perform(multipart("/api/uploads")
                        .file(new MockMultipartFile("files", "a.png", "image/png", PNG))
                        .header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(org.hamcrest.Matchers.matchesPattern("^/uploads/[0-9a-f-]{36}\\.png$")));
    }

    @Test
    void htmlDisguisedAsImageIsRejected() throws Exception {
        mvc.perform(multipart("/api/uploads")
                        .file(new MockMultipartFile("files", "a.png", "image/png", "<script>alert(1)</script>".getBytes()))
                        .header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void requestCannotPointAtForeignPhotoLinks() throws Exception {
        String body = "{\"title\":\"Leak\",\"category\":\"PLUMBING\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"214\","
                + "\"photoUrls\":[\"http://evil.example/pixel.png\"]}";
        mvc.perform(post("/api/requests").header("Authorization", login("maya.chen@sdu.edu.kz"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    // ---------- messages and formats ----------

    @Test
    void validationMessagesAreInEnglish() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"maya.chen@sdu.edu.kz\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("must not be blank")));
    }

    @Test
    void universityEmailDomainIsCaseInsensitive() throws Exception {
        String email = "Case" + System.nanoTime() + "@SDU.EDU.KZ";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Case Test\",\"email\":\"" + email + "\",\"password\":\"secret1\","
                                + "\"dorm\":\"A\",\"room\":\"1\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void forbiddenAndUnauthorizedUseTheSameJsonShape() throws Exception {
        mvc.perform(get("/api/requests"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Please sign in"))
                .andExpect(jsonPath("$.timestamp").exists());
        mvc.perform(get("/api/admin/stats").header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You don't have access to this action"));
    }

    @Test
    void forgotPasswordAnswersTheSameForKnownAndUnknownEmails() throws Exception {
        for (String email : new String[]{"maya.chen@sdu.edu.kz", "nobody@sdu.edu.kz"}) {
            mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\"}"))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void sduIdAccountsGetNoDormFixResetLink() throws Exception {
        kz.sdu.dormfix.domain.User u = new kz.sdu.dormfix.domain.User();
        u.setFullName("Portal Student");
        u.setSduId("250118999");
        u.setEmail("250118999@sdu.placeholder");
        u.setPasswordHash("not-a-real-hash");
        u.setRole(kz.sdu.dormfix.domain.Role.STUDENT);
        users.save(u);

        long before = resetTokens.count();
        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"250118999@sdu.placeholder\"}"))
                .andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(before, resetTokens.count());

        // an ordinary DormFix account still gets a token
        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"lina.park@sdu.edu.kz\"}"))
                .andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(before + 1, resetTokens.count());
    }

    @Test
    void studentsCanSignInThroughSduPortal() throws Exception {
        org.mockito.Mockito.when(sduPortal.login("250118111", "pw")).thenReturn(
                new kz.sdu.dormfix.auth.LoginOutcome.Success(
                        new kz.sdu.dormfix.auth.SduProfile("250118111", "Aruzhan", "Kim", "Student")));
        mvc.perform(post("/api/auth/sdu-login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sduId\":\"250118111\",\"password\":\"pw\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.user.role").value("STUDENT"));
    }

    @Test
    void workersAndAdminsCannotSignInThroughSduPortal() throws Exception {
        for (kz.sdu.dormfix.domain.Role role : new kz.sdu.dormfix.domain.Role[]{
                kz.sdu.dormfix.domain.Role.WORKER, kz.sdu.dormfix.domain.Role.ADMIN}) {
            String sduId = "9" + role.ordinal() + System.nanoTime() % 100000;
            kz.sdu.dormfix.domain.User u = new kz.sdu.dormfix.domain.User();
            u.setFullName("Office " + role);
            u.setSduId(sduId);
            u.setEmail(sduId + "@sdu.edu.kz");
            u.setPasswordHash("not-a-real-hash");
            u.setRole(role);
            users.save(u);

            org.mockito.Mockito.when(sduPortal.login(sduId, "pw")).thenReturn(
                    new kz.sdu.dormfix.auth.LoginOutcome.Success(
                            new kz.sdu.dormfix.auth.SduProfile(sduId, "Office", "Staff", "Staff")));
            mvc.perform(post("/api/auth/sdu-login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sduId\":\"" + sduId + "\",\"password\":\"pw\"}"))
                    .andExpect(status().isForbidden());
        }
    }
}
