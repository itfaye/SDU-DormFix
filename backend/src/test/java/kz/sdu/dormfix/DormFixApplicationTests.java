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
        // the first task that is still waiting to be started (other tests also give this worker tasks)
        long id = 0;
        for (JsonNode task : tasks) {
            if (task.get("status").asText().equals("ASSIGNED")) { id = task.get("id").asLong(); break; }
        }
        org.junit.jupiter.api.Assertions.assertNotEquals(0, id, "the worker has an assigned task");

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
                        .content("{\"fullName\":\"Case Test\",\"email\":\"" + email + "\",\"password\":\"secret-pass-1\","
                                + "\"dorm\":\"A\",\"room\":\"101\"}"))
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

    // ---------- US28 Manage Students ----------

    /** Registers a throw-away student so these tests do not disturb the demo accounts used elsewhere. */
    private String[] newStudent() throws Exception {
        String email = "us28" + System.nanoTime() + "@sdu.edu.kz";
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Us28 Student\",\"email\":\"" + email + "\",\"password\":\"secret-pass-1\","
                                + "\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode n = json.readTree(body);
        return new String[]{email, "Bearer " + n.get("token").asText(), n.get("user").get("id").asText()};
    }

    private String editBody(String dorm, String room, boolean active) {
        return "{\"dorm\":\"" + dorm + "\",\"room\":\"" + room + "\",\"active\":" + active + "}";
    }

    @Test
    void adminCanChangeStudentRoom() throws Exception {
        String[] st = newStudent();
        String admin = login("admin@sdu.edu.kz");
        mvc.perform(put("/api/admin/students/" + st[2]).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(editBody("B", "305", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dorm").value("B"))
                .andExpect(jsonPath("$.room").value("305"))
                .andExpect(jsonPath("$.active").value(true));
        // the change is shown to the student and saved in the directory
        mvc.perform(get("/api/auth/me").header("Authorization", st[1]))
                .andExpect(jsonPath("$.dorm").value("B")).andExpect(jsonPath("$.room").value("305"));
        // and the student is told about it
        mvc.perform(get("/api/notifications").header("Authorization", st[1]))
                .andExpect(jsonPath("$[0].title").value("Your room was updated"));
    }

    @Test
    void deactivatedStudentCannotSignInButHistoryIsKept() throws Exception {
        String[] st = newStudent();
        String admin = login("admin@sdu.edu.kz");
        // the student has one request
        mvc.perform(post("/api/requests").header("Authorization", st[1]).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Tap leaks\",\"category\":\"PLUMBING\",\"priority\":\"LOW\","
                                + "\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated());

        mvc.perform(put("/api/admin/students/" + st[2]).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(editBody("A", "101", false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.totalRequests").value(1));

        // cannot sign in, even with the right password
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + st[0] + "\",\"password\":\"secret-pass-1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("deactivated")));
        // a wrong password still looks like any wrong password (the status is not revealed)
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + st[0] + "\",\"password\":\"wrong-pass\"}"))
                .andExpect(status().isUnauthorized());
        // an already open session stops working
        mvc.perform(get("/api/requests").header("Authorization", st[1])).andExpect(status().isUnauthorized());

        // the history is kept and visible to the administrator
        mvc.perform(get("/api/admin/students").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.email=='" + st[0] + "')].active").value(false))
                .andExpect(jsonPath("$[?(@.email=='" + st[0] + "')].totalRequests").value(1));

        // reactivation restores access
        mvc.perform(put("/api/admin/students/" + st[2]).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(editBody("A", "101", true)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + st[0] + "\",\"password\":\"secret-pass-1\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void onlyAdministratorsCanManageStudents() throws Exception {
        String[] st = newStudent();
        mvc.perform(put("/api/admin/students/" + st[2]).header("Authorization", st[1])
                        .contentType(MediaType.APPLICATION_JSON).content(editBody("B", "9", true)))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/students/" + st[2]).header("Authorization", login("timur.abenov@sdu.edu.kz"))
                        .contentType(MediaType.APPLICATION_JSON).content(editBody("B", "9", true)))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/students/" + st[2]).contentType(MediaType.APPLICATION_JSON)
                        .content(editBody("B", "9", true)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/students").header("Authorization", st[1])).andExpect(status().isForbidden());
    }

    @Test
    void studentEditIsValidatedAndOnlyForStudents() throws Exception {
        String[] st = newStudent();
        String admin = login("admin@sdu.edu.kz");
        mvc.perform(put("/api/admin/students/" + st[2]).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(editBody("A", "  ", true)))
                .andExpect(status().isBadRequest());
        // a worker is not a student, so this endpoint cannot touch it
        String workerToken = login("timur.abenov@sdu.edu.kz");
        String workerId = json.readTree(mvc.perform(get("/api/auth/me").header("Authorization", workerToken))
                .andReturn().getResponse().getContentAsString()).get("id").asText();
        mvc.perform(put("/api/admin/students/" + workerId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(editBody("A", "1", true)))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/admin/students/99999").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(editBody("A", "1", true)))
                .andExpect(status().isNotFound());
        // untouched
        mvc.perform(get("/api/auth/me").header("Authorization", st[1])).andExpect(jsonPath("$.room").value("101"));
    }

    // ---------- US29 Chat with Maintenance Team ----------

    private String dmBody(String text) {
        return "{\"text\":\"" + text + "\"}";
    }

    private String dmBody(long studentId, String text) {
        return "{\"studentId\":" + studentId + ",\"text\":\"" + text + "\"}";
    }

    /** Creates a request for the given student and returns its id. */
    private long newRequest(String studentToken) throws Exception {
        String body = mvc.perform(post("/api/requests").header("Authorization", studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Radiator is cold\",\"category\":\"HEATING\",\"priority\":\"LOW\","
                                + "\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    @Test
    void studentMessageReachesTheOfficeAndTheReplyComesBack() throws Exception {
        String[] st = newStudent();
        String admin = login("admin@sdu.edu.kz");
        long id = Long.parseLong(st[2]);

        // the student writes
        mvc.perform(post("/api/messages").header("Authorization", st[1]).contentType(MediaType.APPLICATION_JSON)
                        .content(dmBody("Hello, the radiator is cold")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.text").value("Hello, the radiator is cold"))
                .andExpect(jsonPath("$.senderRole").value("STUDENT"));

        // it appears in the administrators' inbox as unread
        mvc.perform(get("/api/messages/conversations").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.studentId==" + id + ")].unread").value(1))
                .andExpect(jsonPath("$[?(@.studentId==" + id + ")].lastText").value("Hello, the radiator is cold"));
        mvc.perform(get("/api/messages/unread-count").header("Authorization", admin))
                .andExpect(jsonPath("$.count").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        // opening the conversation shows the message and clears the counter
        mvc.perform(get("/api/messages/thread").param("studentId", st[2]).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].text").value("Hello, the radiator is cold"));
        mvc.perform(get("/api/messages/conversations").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.studentId==" + id + ")].unread").value(0));

        // the administrator answers
        mvc.perform(post("/api/messages").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(dmBody(id, "We will come tomorrow")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderRole").value("ADMIN"));

        // the student sees one unread message, then opens the conversation: both messages are there
        mvc.perform(get("/api/messages/unread-count").header("Authorization", st[1]))
                .andExpect(jsonPath("$.count").value(1));
        mvc.perform(get("/api/messages/conversations").header("Authorization", st[1]))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].unread").value(1));
        mvc.perform(get("/api/messages/thread").header("Authorization", st[1]))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[1].text").value("We will come tomorrow"))
                // the student's own message was opened by the office, so it is marked as read
                .andExpect(jsonPath("$.messages[0].readAt").isNotEmpty());
        mvc.perform(get("/api/messages/unread-count").header("Authorization", st[1]))
                .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void emptyMessageIsNotSent() throws Exception {
        String[] st = newStudent();
        for (String empty : new String[]{"", "   "}) {
            mvc.perform(post("/api/messages").header("Authorization", st[1]).contentType(MediaType.APPLICATION_JSON)
                            .content(dmBody(empty)))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/messages/thread").header("Authorization", st[1]))
                .andExpect(jsonPath("$.messages.length()").value(0));
    }

    @Test
    void conversationsStayPrivateAndOnlyStudentsAndAdminsUseThem() throws Exception {
        String[] a = newStudent();
        String[] b = newStudent();
        mvc.perform(post("/api/messages").header("Authorization", a[1]).contentType(MediaType.APPLICATION_JSON)
                        .content(dmBody("my private question")))
                .andExpect(status().isCreated());

        // another student gets only their own, empty conversation, even when asking for the other one
        mvc.perform(get("/api/messages/thread").param("studentId", a[2]).header("Authorization", b[1]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(Long.parseLong(b[2])))
                .andExpect(jsonPath("$.messages.length()").value(0));
        mvc.perform(post("/api/messages").header("Authorization", b[1]).contentType(MediaType.APPLICATION_JSON)
                        .content(dmBody(Long.parseLong(a[2]), "intruder")))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/messages/thread").header("Authorization", a[1]))
                .andExpect(jsonPath("$.messages.length()").value(1));   // "intruder" went to b's own conversation
        // a student's inbox is just that student
        mvc.perform(get("/api/messages/conversations").header("Authorization", b[1]))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].studentId").value(Long.parseLong(b[2])));

        // nobody signed in
        mvc.perform(get("/api/messages/thread")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/messages").contentType(MediaType.APPLICATION_JSON).content(dmBody("hi")))
                .andExpect(status().isUnauthorized());

        // workers have no private messages
        String worker = login("timur.abenov@sdu.edu.kz");
        mvc.perform(get("/api/messages/thread").header("Authorization", worker)).andExpect(status().isForbidden());
        mvc.perform(get("/api/messages/conversations").header("Authorization", worker)).andExpect(status().isForbidden());
        mvc.perform(post("/api/messages").header("Authorization", worker).contentType(MediaType.APPLICATION_JSON)
                        .content(dmBody(Long.parseLong(a[2]), "hi")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/messages/unread-count").header("Authorization", worker))
                .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void administratorMustNameAnExistingStudent() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        mvc.perform(post("/api/messages").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(dmBody("to nobody")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/messages").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(dmBody(99999, "to nobody")))
                .andExpect(status().isNotFound());
        // a worker is not a student
        String workerToken = login("timur.abenov@sdu.edu.kz");
        String workerId = json.readTree(mvc.perform(get("/api/auth/me").header("Authorization", workerToken))
                .andReturn().getResponse().getContentAsString()).get("id").asText();
        mvc.perform(post("/api/messages").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(dmBody(Long.parseLong(workerId), "hello worker")))
                .andExpect(status().isNotFound());
    }

    @Test
    void messageCanBeLinkedToTheStudentsOwnRequestOnly() throws Exception {
        String[] a = newStudent();
        String[] b = newStudent();
        long requestOfA = newRequest(a[1]);

        // another student cannot link to it, and learns nothing about it
        mvc.perform(post("/api/messages").header("Authorization", b[1]).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"about that\",\"requestId\":" + requestOfA + "}"))
                .andExpect(status().isNotFound());

        // the owner can, and the administrator sees the link in the conversation
        mvc.perform(post("/api/messages").header("Authorization", a[1]).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"about my request\",\"requestId\":" + requestOfA + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestId").value(requestOfA))
                .andExpect(jsonPath("$.requestNumber").value(org.hamcrest.Matchers.startsWith("#")))
                .andExpect(jsonPath("$.requestTitle").value("Radiator is cold"));
        mvc.perform(get("/api/messages/thread").param("studentId", a[2]).header("Authorization", login("admin@sdu.edu.kz")))
                .andExpect(jsonPath("$.messages[0].requestId").value(requestOfA));

        // cancelling the request keeps the message and drops only the link
        mvc.perform(delete("/api/requests/" + requestOfA).header("Authorization", a[1])).andExpect(status().isNoContent());
        mvc.perform(get("/api/messages/thread").header("Authorization", a[1]))
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].text").value("about my request"))
                .andExpect(jsonPath("$.messages[0].requestId").doesNotExist());
    }

    @Test
    void administratorCannotWriteToADeactivatedStudent() throws Exception {
        String[] st = newStudent();
        String admin = login("admin@sdu.edu.kz");
        mvc.perform(put("/api/admin/students/" + st[2]).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(editBody("A", "101", false)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/messages").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(dmBody(Long.parseLong(st[2]), "are you there")))
                .andExpect(status().isBadRequest());
    }

    // ---------- US26 Report Same Existing Problem ----------

    private String inDorm(String[] student, String dorm) throws Exception {
        // moving is a request that the office approves
        String id = json.readTree(mvc.perform(post("/api/room-change").header("Authorization", student[1])
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dorm\":\"" + dorm + "\",\"room\":\"107\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
        mvc.perform(post("/api/admin/room-changes/" + id + "/approve").header("Authorization", login("admin@sdu.edu.kz")))
                .andExpect(status().isOk());
        return student[1];
    }

    /** An unresolved incident for dormitory A made from one request of {@code owner}; returns the incident id. */
    private long newIncident(String admin, String ownerToken) throws Exception {
        // furniture is never grouped automatically, so the administrator's incident is the only one
        long requestId = json.readTree(mvc.perform(post("/api/requests").header("Authorization", ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Desk is broken\",\"category\":\"FURNITURE\",\"priority\":\"LOW\","
                                + "\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        String categories = mvc.perform(get("/api/categories").header("Authorization", ownerToken))
                .andReturn().getResponse().getContentAsString();
        long workerId = 0;
        for (JsonNode c : json.readTree(categories)) {
            if (c.get("id").asText().equals("FURNITURE")) workerId = c.get("worker").get("id").asLong();
        }
        String body = mvc.perform(post("/api/incidents").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Cold radiators\",\"location\":\"Dorm A · Floor 2 · Heating\","
                                + "\"description\":\"Heating is off on the 2nd floor\",\"priority\":\"HIGH\","
                                + "\"workerId\":" + workerId + ",\"requestIds\":[" + requestId + "]}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    @Test
    void studentCanLinkThemselvesToAnExistingProblem() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        String[] owner = newStudent();
        long incident = newIncident(admin, owner[1]);
        String[] other = newStudent();

        // the student sees the problem of their own dormitory
        mvc.perform(get("/api/known-problems").header("Authorization", other[1]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + incident + ")].title").value("Cold radiators"))
                .andExpect(jsonPath("$[?(@.id==" + incident + ")].joined").value(false))
                .andExpect(jsonPath("$[?(@.id==" + incident + ")].affected").value(1));

        // "I have this problem too": linked, and no request is created
        mvc.perform(post("/api/known-problems/" + incident + "/same").header("Authorization", other[1]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.joined").value(true))
                .andExpect(jsonPath("$.affected").value(2));
        mvc.perform(get("/api/requests").header("Authorization", other[1]))
                .andExpect(jsonPath("$.length()").value(0));

        // the administrator sees who else is affected
        mvc.perform(get("/api/incidents").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id==" + incident + ")].sameProblem[0].studentName").value("Us28 Student"))
                .andExpect(jsonPath("$[?(@.id==" + incident + ")].sameProblem.length()").value(1));
    }

    @Test
    void askingTwiceKeepsOneLinkAndCreatesNoDuplicateRequest() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        String[] owner = newStudent();
        long incident = newIncident(admin, owner[1]);
        String[] other = newStudent();

        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/known-problems/" + incident + "/same").header("Authorization", other[1]))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.affected").value(2));
        }
        // the owner of a linked request is already part of it: nothing is added
        mvc.perform(post("/api/known-problems/" + incident + "/same").header("Authorization", owner[1]))
                .andExpect(status().isOk()).andExpect(jsonPath("$.joined").value(true))
                .andExpect(jsonPath("$.affected").value(2));

        mvc.perform(get("/api/incidents").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id==" + incident + ")].sameProblem.length()").value(1))
                .andExpect(jsonPath("$[?(@.id==" + incident + ")].requests.length()").value(1));
        mvc.perform(get("/api/requests").header("Authorization", other[1])).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void otherResidentsAndDormitoriesStayHidden() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        String[] owner = newStudent();
        long incident = newIncident(admin, owner[1]);

        // a student of another dormitory neither sees nor can join it (and cannot tell it exists)
        String[] far = newStudent();
        inDorm(far, "B");
        mvc.perform(get("/api/known-problems").header("Authorization", far[1]))
                .andExpect(jsonPath("$[?(@.id==" + incident + ")]").isEmpty());
        mvc.perform(post("/api/known-problems/" + incident + "/same").header("Authorization", far[1]))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/known-problems/99999/same").header("Authorization", far[1]))
                .andExpect(status().isNotFound());

        // what a student gets is only the problem itself: no names, rooms or requests of other residents
        String near = mvc.perform(get("/api/known-problems").header("Authorization", newStudent()[1]))
                .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertFalse(near.contains("Us28 Student"), "a resident's name leaked");
        org.junit.jupiter.api.Assertions.assertFalse(near.contains("requests"), "request data leaked");
        org.junit.jupiter.api.Assertions.assertFalse(near.contains("reporter"), "reporter data leaked");

        // the full incident list stays administrator-only
        mvc.perform(get("/api/incidents").header("Authorization", owner[1])).andExpect(status().isForbidden());

        // only students use this, and only when signed in
        mvc.perform(get("/api/known-problems")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/known-problems/" + incident + "/same")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/known-problems").header("Authorization", login("timur.abenov@sdu.edu.kz")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/known-problems/" + incident + "/same").header("Authorization", admin))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentsWhoReportedTheSameProblemHearAboutTheRepair() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        String[] owner = newStudent();
        long incident = newIncident(admin, owner[1]);
        String[] other = newStudent();
        mvc.perform(post("/api/known-problems/" + incident + "/same").header("Authorization", other[1]))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/incidents/" + incident + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/notifications").header("Authorization", other[1]))
                .andExpect(jsonPath("$[0].title").value("Repair started"));

        mvc.perform(patch("/api/incidents/" + incident + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/notifications").header("Authorization", other[1]))
                .andExpect(jsonPath("$[0].title").value("Problem resolved"));

        // a resolved problem is no longer offered and cannot be joined
        mvc.perform(get("/api/known-problems").header("Authorization", newStudent()[1]))
                .andExpect(jsonPath("$[?(@.id==" + incident + ")]").isEmpty());
        mvc.perform(post("/api/known-problems/" + incident + "/same").header("Authorization", newStudent()[1]))
                .andExpect(status().isNotFound());
    }

    // ---------- security: sign-in limits, password rules, sessions ----------

    private static final String STUDENT_PASSWORD = "secret-pass-1";

    /** Makes the request look like it comes from another address, so tests do not share the same counters. */
    private static org.springframework.test.web.servlet.request.RequestPostProcessor from(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private org.springframework.test.web.servlet.ResultActions tryLogin(String email, String password, String address) throws Exception {
        return mvc.perform(post("/api/auth/login").with(from(address)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    @Test
    void repeatedWrongPasswordsBlockSigningInForAWhile() throws Exception {
        String[] st = newStudent();
        for (int i = 0; i < 5; i++) tryLogin(st[0], "wrong-password", "10.1.0.1").andExpect(status().isUnauthorized());
        // blocked even with the right password
        tryLogin(st[0], STUDENT_PASSWORD, "10.1.0.1").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("try again")));
        // a stranger's failures do not lock the owner out when they sign in from their own address
        tryLogin(st[0], STUDENT_PASSWORD, "10.1.0.2").andExpect(status().isOk());
    }

    @Test
    void unknownAccountsAreLimitedExactlyLikeKnownOnes() throws Exception {
        for (int i = 0; i < 5; i++) tryLogin("nobody-here@sdu.edu.kz", "x", "10.1.0.3").andExpect(status().isUnauthorized());
        tryLogin("nobody-here@sdu.edu.kz", "x", "10.1.0.3").andExpect(status().isTooManyRequests());
    }

    @Test
    void aSuccessfulSignInStartsAFreshCount() throws Exception {
        String[] st = newStudent();
        for (int i = 0; i < 3; i++) tryLogin(st[0], "wrong-password", "10.1.0.4").andExpect(status().isUnauthorized());
        tryLogin(st[0], STUDENT_PASSWORD, "10.1.0.4").andExpect(status().isOk());
        // 3 + 4 failures would be over the limit without the reset
        for (int i = 0; i < 4; i++) tryLogin(st[0], "wrong-password", "10.1.0.4").andExpect(status().isUnauthorized());
    }

    @Test
    void oneAddressCannotTryManyAccounts() throws Exception {
        for (int i = 0; i < 30; i++) tryLogin("nobody" + i + "@sdu.edu.kz", "x", "10.1.0.5").andExpect(status().isUnauthorized());
        tryLogin("somebody-new@sdu.edu.kz", "x", "10.1.0.5").andExpect(status().isTooManyRequests());
    }

    @Test
    void sduPortalGuessingIsLimitedBeforeItReachesThePortal() throws Exception {
        org.mockito.Mockito.when(sduPortal.login("250000001", "bad"))
                .thenReturn(new kz.sdu.dormfix.auth.LoginOutcome.Failed());
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/sdu-login").with(from("10.1.0.6")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sduId\":\"250000001\",\"password\":\"bad\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/sdu-login").with(from("10.1.0.6")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sduId\":\"250000001\",\"password\":\"bad\"}"))
                .andExpect(status().isTooManyRequests());
        org.mockito.Mockito.verify(sduPortal, org.mockito.Mockito.times(5)).login("250000001", "bad");
    }

    @Test
    void confirmationCodeGuessingIsLimited() throws Exception {
        org.mockito.Mockito.when(sduPortal.verifyCode("pending-guess", "000000")).thenReturn(java.util.Optional.empty());
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/sdu-verify-code").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"pendingId\":\"pending-guess\",\"code\":\"000000\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/sdu-verify-code").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pendingId\":\"pending-guess\",\"code\":\"000000\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void passwordResetRequestsAreLimitedWithoutTellingTheCaller() throws Exception {
        String[] st = newStudent();
        long before = resetTokens.count();
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/forgot-password").with(from("10.1.0.7")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + st[0] + "\"}"))
                    .andExpect(status().isOk());   // always the same neutral answer
        }
        org.junit.jupiter.api.Assertions.assertEquals(before + 3, resetTokens.count(), "only 3 reset links per e-mail and hour");
    }

    @Test
    void weakPasswordsAreRefusedAtRegistration() throws Exception {
        String[] weak = {"1234567", "12345678", "password123", "aaaaaaaaaa"};
        for (String pw : weak) {
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"fullName\":\"Weak\",\"email\":\"weak" + System.nanoTime() + "@sdu.edu.kz\","
                                    + "\"password\":\"" + pw + "\",\"dorm\":\"A\",\"room\":\"101\"}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Strong\",\"email\":\"strong" + System.nanoTime() + "@sdu.edu.kz\","
                                + "\"password\":\"Strong-pass-9\",\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated());
    }

    private void giveResetToken(String email, String storedValue) {
        kz.sdu.dormfix.domain.PasswordResetToken token = new kz.sdu.dormfix.domain.PasswordResetToken();
        token.setToken(storedValue);
        token.setUser(users.findByEmailIgnoreCase(email).orElseThrow());
        token.setExpiresAt(java.time.Instant.now().plusSeconds(600));
        resetTokens.save(token);
    }

    @Test
    void resettingThePasswordSignsOutOldSessionsAndWorksOnce() throws Exception {
        String[] st = newStudent();
        giveResetToken(st[0], kz.sdu.dormfix.service.TokenHasher.sha256("known-reset-token-1"));
        mvc.perform(get("/api/requests").header("Authorization", st[1])).andExpect(status().isOk());

        // an easy password is refused and does not use up the link
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"known-reset-token-1\",\"newPassword\":\"12345678\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"known-reset-token-1\",\"newPassword\":\"Brand-new-pass-1\"}"))
                .andExpect(status().isOk());

        // the session opened before the reset no longer works, the new password does
        mvc.perform(get("/api/requests").header("Authorization", st[1])).andExpect(status().isUnauthorized());
        tryLogin(st[0], STUDENT_PASSWORD, "10.1.0.8").andExpect(status().isUnauthorized());
        String fresh = json.readTree(tryLogin(st[0], "Brand-new-pass-1", "10.1.0.8").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("token").asText();
        mvc.perform(get("/api/requests").header("Authorization", "Bearer " + fresh)).andExpect(status().isOk());

        // the link works only once
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"known-reset-token-1\",\"newPassword\":\"Another-pass-2\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void resetTokensAreStoredHashedSoAStoredValueCannotBeUsedAsALink() throws Exception {
        String[] st = newStudent();
        giveResetToken(st[0], "plain-text-token-in-the-database");   // what the database used to hold
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"plain-text-token-in-the-database\",\"newPassword\":\"Brand-new-pass-1\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- errors that name the field, and security headers ----------

    @Test
    void validationErrorsNameTheFieldSoTheFormCanShowThemNextToIt() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        mvc.perform(post("/api/requests").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"  \",\"category\":\"OTHER\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.room").exists())
                .andExpect(jsonPath("$.fieldErrors.dorm").doesNotExist());
    }

    @Test
    void passwordAndEmailProblemsAtRegistrationPointAtTheirFields() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"A\",\"email\":\"field" + System.nanoTime() + "@sdu.edu.kz\","
                                + "\"password\":\"password123\",\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(org.hamcrest.Matchers.containsString("too easy")));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"A\",\"email\":\"maya.chen@sdu.edu.kz\","
                                + "\"password\":\"Strong-pass-9\",\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.email").exists());
        // an error that is not about one field has no fieldErrors
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"maya.chen@sdu.edu.kz\",\"password\":\"wrong-pass-1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    @Test
    void responsesCarryBasicSecurityHeaders() throws Exception {
        mvc.perform(get("/api/categories").header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", org.hamcrest.Matchers.containsString("camera=()")));
        // HSTS only makes sense (and is only sent) over HTTPS
        mvc.perform(get("/api/categories").secure(true).header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(header().string("Strict-Transport-Security", org.hamcrest.Matchers.containsString("max-age=31536000")));
        mvc.perform(get("/api/categories").header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(header().doesNotExist("Strict-Transport-Security"));
    }

    @Test
    void uploadedFilesAreSentSandboxedSoNothingInThemCanRun() throws Exception {
        String url = json.readTree(mvc.perform(multipart("/api/uploads")
                        .file(new MockMultipartFile("files", "a.png", "image/png", PNG))
                        .header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andReturn().getResponse().getContentAsString()).get(0).asText();
        mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    // ---------- repair notes, written feedback, worker management, password and phone ----------

    /** Books a visit with the plumber for {@code token}'s student and returns the request id. */
    private long bookPlumber(String token, int daysAhead, int hour) throws Exception {
        long workerId = 0;
        for (JsonNode c : json.readTree(mvc.perform(get("/api/categories").header("Authorization", token))
                .andReturn().getResponse().getContentAsString())) {
            if (c.get("id").asText().equals("PLUMBING")) workerId = c.get("worker").get("id").asLong();
        }
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Almaty")).plusDays(daysAhead);
        String body = mvc.perform(post("/api/requests").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Tap leaks\",\"category\":\"PLUMBING\",\"priority\":\"LOW\",\"dorm\":\"A\","
                                + "\"room\":\"101\",\"workerId\":" + workerId + ",\"visitDate\":\"" + date + "\",\"visitHour\":" + hour + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private String uploadPhoto(String token) throws Exception {
        return json.readTree(mvc.perform(multipart("/api/uploads").file(new MockMultipartFile("files", "a.png", "image/png", PNG))
                .header("Authorization", token)).andReturn().getResponse().getContentAsString()).get(0).asText();
    }

    private org.springframework.test.web.servlet.ResultActions setStatus(String token, long id, String body) throws Exception {
        return mvc.perform(patch("/api/requests/" + id + "/status").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void aWorkerMustDescribeTheRepairAndMayAttachAPhoto() throws Exception {
        String[] st = newStudent();
        String worker = login("timur.abenov@sdu.edu.kz");
        long id = bookPlumber(st[1], 8, 9);
        setStatus(worker, id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());

        // finishing without saying what was done is refused, and the message names the field
        setStatus(worker, id, "{\"status\":\"COMPLETED\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.note").exists());
        setStatus(worker, id, "{\"status\":\"COMPLETED\",\"note\":\"   \"}").andExpect(status().isBadRequest());
        // photos must be ones uploaded here
        setStatus(worker, id, "{\"status\":\"COMPLETED\",\"note\":\"Done\",\"photoUrls\":[\"http://evil.example/x.png\"]}")
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/requests/" + id).header("Authorization", worker)).andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        String photo = uploadPhoto(worker);
        setStatus(worker, id, "{\"status\":\"COMPLETED\",\"note\":\"Replaced the valve\",\"photoUrls\":[\"" + photo + "\"]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));

        // the student sees the worker's note with the photo, and the dated steps of the progress timeline
        mvc.perform(get("/api/requests/" + id + "/updates").header("Authorization", st[1]))
                .andExpect(jsonPath("$[?(@.type=='COMMENT' && @.authorRole=='WORKER')].text").value("Replaced the valve"))
                .andExpect(jsonPath("$[?(@.type=='COMMENT' && @.authorRole=='WORKER')].photoUrls[0]").value(photo))
                .andExpect(jsonPath("$[?(@.toStatus=='ASSIGNED')].type").value("STATUS"))
                .andExpect(jsonPath("$[?(@.toStatus=='IN_PROGRESS')].type").value("STATUS"))
                .andExpect(jsonPath("$[?(@.toStatus=='COMPLETED')].type").value("STATUS"));

        // the student may say why it is not fixed when sending it back
        setStatus(st[1], id, "{\"status\":\"IN_PROGRESS\",\"note\":\"Still dripping\"}").andExpect(status().isOk());
        mvc.perform(get("/api/requests/" + id + "/updates").header("Authorization", worker))
                .andExpect(jsonPath("$[?(@.authorRole=='STUDENT' && @.type=='COMMENT')].text").value("Still dripping"));
    }

    @Test
    void studentCanLeaveWrittenFeedbackWithTheRating() throws Exception {
        String[] st = newStudent();
        String worker = login("timur.abenov@sdu.edu.kz");
        long id = bookPlumber(st[1], 8, 10);
        setStatus(worker, id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        setStatus(worker, id, "{\"status\":\"COMPLETED\",\"note\":\"Fixed\"}").andExpect(status().isOk());

        // too long: refused, with the message at the field
        mvc.perform(post("/api/requests/" + id + "/confirm").header("Authorization", st[1]).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"feedback\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.feedback").exists());

        mvc.perform(post("/api/requests/" + id + "/confirm").header("Authorization", st[1]).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":4,\"feedback\":\"  Quick and tidy  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(4))
                .andExpect(jsonPath("$.ratingFeedback").value("Quick and tidy"));
        // the administrator sees it too, and it is part of the history
        mvc.perform(get("/api/requests/" + id).header("Authorization", login("admin@sdu.edu.kz")))
                .andExpect(jsonPath("$.ratingFeedback").value("Quick and tidy"));
        mvc.perform(get("/api/requests/" + id + "/updates").header("Authorization", st[1]))
                .andExpect(jsonPath("$[?(@.toStatus=='CONFIRMED')].text",
                        org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.containsString("Quick and tidy"))));
    }

    @Test
    void administratorManagesWorkerAvailabilityAccountAndPassword() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        String email = "spare" + System.nanoTime() + "@sdu.edu.kz";
        // sorts before the other worker of OTHER, so this one is offered first
        JsonNode created = json.readTree(mvc.perform(post("/api/admin/workers").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Aaa Spare Worker\",\"email\":\"" + email + "\",\"specialty\":\"Spare\",\"categories\":[\"OTHER\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long id = created.get("user").get("id").asLong();
        String oldTemp = created.get("tempPassword").asText();
        String student = login("maya.chen@sdu.edu.kz");
        String edit = "{\"fullName\":\"Aaa Spare Worker\",\"specialty\":\"Spare\",\"categories\":[\"OTHER\"],\"available\":%s,\"active\":%s}";

        mvc.perform(get("/api/categories").header("Authorization", student))
                .andExpect(jsonPath("$[?(@.id=='OTHER')].worker.id").value((int) id));

        // not available: no longer offered for booking, and booking that worker directly is refused
        mvc.perform(put("/api/admin/workers/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(edit, false, true)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false));
        mvc.perform(get("/api/categories").header("Authorization", student))
                .andExpect(jsonPath("$[?(@.id=='OTHER')].worker.id").value(org.hamcrest.Matchers.not((int) id)));
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Almaty")).plusDays(9);
        mvc.perform(post("/api/requests").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Other\",\"category\":\"OTHER\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"214\","
                                + "\"workerId\":" + id + ",\"visitDate\":\"" + date + "\",\"visitHour\":9}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.fieldErrors.workerId").exists());

        // available again, then deactivated: cannot sign in, session closed, no longer listed
        mvc.perform(put("/api/admin/workers/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(edit, true, true))).andExpect(status().isOk());
        String workerToken = login(email, oldTemp);
        mvc.perform(get("/api/requests").header("Authorization", workerToken)).andExpect(status().isOk());
        mvc.perform(put("/api/admin/workers/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(edit, true, false))).andExpect(status().isOk());
        mvc.perform(get("/api/requests").header("Authorization", workerToken)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + oldTemp + "\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/workers").header("Authorization", admin)).andExpect(jsonPath("$[?(@.id==" + id + ")]").isEmpty());
        mvc.perform(get("/api/admin/workers").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.id==" + id + ")].active").value(false));

        // a new temporary password replaces the old one and closes every session
        mvc.perform(put("/api/admin/workers/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(edit, true, true))).andExpect(status().isOk());
        String reopened = login(email, oldTemp);
        String newTemp = json.readTree(mvc.perform(post("/api/admin/workers/" + id + "/reset-password").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("tempPassword").asText();
        mvc.perform(get("/api/requests").header("Authorization", reopened)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + oldTemp + "\"}")).andExpect(status().isUnauthorized());
        login(email, newTemp);

        // only administrators, and only for real workers
        mvc.perform(put("/api/admin/workers/" + id).header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                .content(String.format(edit, true, true))).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/workers/" + id + "/reset-password").header("Authorization", login("timur.abenov@sdu.edu.kz")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/workers/99999").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content(String.format(edit, true, true))).andExpect(status().isNotFound());

        // leave the spare worker switched off so the other tests are not affected by it
        mvc.perform(put("/api/admin/workers/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content(String.format(edit, false, false))).andExpect(status().isOk());
    }

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private org.springframework.test.web.servlet.ResultActions changePassword(String token, String current, String next, String address) throws Exception {
        return mvc.perform(post("/api/auth/change-password").with(from(address)).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}"));
    }

    @Test
    void aUserCanChangeTheirOwnPasswordAndOtherSessionsEnd() throws Exception {
        String[] st = newStudent();
        // a wrong current password is a 400 (a 401 would sign the person out of the website)
        changePassword(st[1], "wrong-pass-1", "Brand-new-pass-1", "10.2.0.1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.currentPassword").exists());
        changePassword(st[1], STUDENT_PASSWORD, STUDENT_PASSWORD, "10.2.0.1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.newPassword").exists());
        changePassword(st[1], STUDENT_PASSWORD, "12345678", "10.2.0.1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.newPassword").exists());
        mvc.perform(post("/api/auth/change-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"x\",\"newPassword\":\"Brand-new-pass-1\"}")).andExpect(status().isUnauthorized());

        String fresh = "Bearer " + json.readTree(changePassword(st[1], STUDENT_PASSWORD, "Brand-new-pass-1", "10.2.0.1")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
        mvc.perform(get("/api/requests").header("Authorization", st[1])).andExpect(status().isUnauthorized());   // the old session
        mvc.perform(get("/api/requests").header("Authorization", fresh)).andExpect(status().isOk());            // this one goes on
        tryLogin(st[0], STUDENT_PASSWORD, "10.2.0.2").andExpect(status().isUnauthorized());
        tryLogin(st[0], "Brand-new-pass-1", "10.2.0.2").andExpect(status().isOk());
    }

    @Test
    void guessingTheCurrentPasswordIsLimitedAndSduAccountsUseThePortal() throws Exception {
        String[] st = newStudent();
        for (int i = 0; i < 5; i++) {
            changePassword(st[1], "wrong-pass-" + i, "Brand-new-pass-1", "10.2.0.3").andExpect(status().isBadRequest());
        }
        changePassword(st[1], STUDENT_PASSWORD, "Brand-new-pass-1", "10.2.0.3").andExpect(status().isTooManyRequests());

        org.mockito.Mockito.when(sduPortal.login("250009999", "pw")).thenReturn(new kz.sdu.dormfix.auth.LoginOutcome.Success(
                new kz.sdu.dormfix.auth.SduProfile("250009999", "Sdu", "Student", "Student")));
        String sduToken = "Bearer " + json.readTree(mvc.perform(post("/api/auth/sdu-login").with(from("10.2.0.4"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sduId\":\"250009999\",\"password\":\"pw\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
        changePassword(sduToken, "anything", "Brand-new-pass-1", "10.2.0.5").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("SDU")));
    }

    @Test
    void phoneNumberIsValidatedAndShownToTheWorkerAndAdministrators() throws Exception {
        String[] st = newStudent();
        String profile = "{\"fullName\":\"Phone Student\",\"dorm\":\"A\",\"room\":\"101\",\"phone\":\"%s\"}";
        mvc.perform(put("/api/auth/profile").header("Authorization", st[1]).contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(profile, "abc")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.phone").exists());
        mvc.perform(put("/api/auth/profile").header("Authorization", st[1]).contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(profile, "+7 701 555 0214")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("+7 701 555 0214"));

        long id = bookPlumber(st[1], 8, 11);
        for (String viewer : new String[]{login("timur.abenov@sdu.edu.kz"), login("admin@sdu.edu.kz"), st[1]}) {
            mvc.perform(get("/api/requests/" + id).header("Authorization", viewer))
                    .andExpect(jsonPath("$.reporterPhone").value("+7 701 555 0214"));
        }
        // another worker or student cannot open the request at all, so the number stays private
        mvc.perform(get("/api/requests/" + id).header("Authorization", login("priya.nair@sdu.edu.kz"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/requests/" + id).header("Authorization", newStudent()[1])).andExpect(status().isNotFound());

        // clearing it
        mvc.perform(put("/api/auth/profile").header("Authorization", st[1]).contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(profile, "")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void studentCanSendACompletedRepairBackAndOthersCannot() throws Exception {
        String maya = login("maya.chen@sdu.edu.kz");
        String timur = login("timur.abenov@sdu.edu.kz");
        long worker = 0;
        for (JsonNode c : json.readTree(mvc.perform(get("/api/categories").header("Authorization", maya))
                .andReturn().getResponse().getContentAsString())) {
            if (c.get("id").asText().equals("PLUMBING")) worker = c.get("worker").get("id").asLong();
        }
        String body = "{\"title\":\"Tap still drips\",\"category\":\"PLUMBING\",\"priority\":\"LOW\",\"dorm\":\"A\","
                + "\"room\":\"214\",\"workerId\":" + worker + ",\"visitDate\":\""
                + LocalDate.now(ZoneId.of("Asia/Almaty")).plusDays(11) + "\",\"visitHour\":10}";
        long id = json.readTree(mvc.perform(post("/api/requests").header("Authorization", maya)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(patch("/api/requests/" + id + "/status").header("Authorization", timur)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}")).andExpect(status().isOk());
        mvc.perform(patch("/api/requests/" + id + "/status").header("Authorization", timur)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"COMPLETED\",\"note\":\"Changed the washer\"}"))
                .andExpect(status().isOk());

        // another student cannot even see it, so it cannot reopen it
        mvc.perform(patch("/api/requests/" + id + "/status").header("Authorization", login("lina.park@sdu.edu.kz"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}")).andExpect(status().isNotFound());
        // the owner can: "Not fixed yet"
        mvc.perform(patch("/api/requests/" + id + "/status").header("Authorization", maya)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\",\"note\":\"Still dripping\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    // ---------- room numbers, dormitories and consistency fixes ----------

    private String registerBody(String email, String dorm, String room) {
        return "{\"fullName\":\"Room Tester\",\"email\":\"" + email + "\",\"password\":\"Strong-pass-9\",\"dorm\":\""
                + dorm + "\",\"room\":\"" + room + "\"}";
    }

    @Test
    void roomsAreThreeDigitsAndStudentsLiveOnlyInLivingRooms() throws Exception {
        // letters, wrong length, floor 0, a place that does not exist
        for (String bad : new String[]{"abc", "21", "2145", "014", "130", "2 4", "21a"}) {
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content(registerBody("room" + Math.abs(bad.hashCode()) + "@sdu.edu.kz", "A", bad)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.room").exists());
        }
        // study rooms, lounges and the kitchen are not somebody's home
        for (String shared : new String[]{"125", "126", "127", "128", "129", "925"}) {
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content(registerBody("shared" + shared + "@sdu.edu.kz", "B", shared)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.room").exists());
        }
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("dorme@sdu.edu.kz", "E", "101")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.dorm").exists());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("last@sdu.edu.kz", "c", "924")))
                .andExpect(status().isCreated());
    }

    @Test
    void profileAndAdminEditUseTheSameRoomRules() throws Exception {
        String student = login("maya.chen@sdu.edu.kz");
        mvc.perform(put("/api/auth/profile").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Maya Chen\",\"dorm\":\"A\",\"room\":\"21B\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.room").exists());
        mvc.perform(put("/api/auth/profile").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Maya Chen\",\"dorm\":\"A\",\"room\":\"227\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/auth/profile").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Maya Chen\",\"dorm\":\"a\",\"room\":\"214\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.dorm").value("A"));

        String admin = login("admin@sdu.edu.kz");
        long id = 0;
        for (JsonNode st : json.readTree(mvc.perform(get("/api/admin/students").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString())) {
            if (st.get("email").asText().equals("noah.kim@sdu.edu.kz")) id = st.get("id").asLong();
        }
        mvc.perform(put("/api/admin/students/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(editBody("C", "129", true)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.room").exists());
        mvc.perform(put("/api/admin/students/" + id).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(editBody("C", "112", true)))
                .andExpect(status().isOk());
    }

    @Test
    void aProblemMayBeReportedInASharedRoomButNotInARoomThatDoesNotExist() throws Exception {
        String student = login("lina.park@sdu.edu.kz");
        for (String shared : new String[]{"125", "127", "129"}) {
            mvc.perform(post("/api/requests").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Broken in " + shared + "\",\"category\":\"OTHER\",\"priority\":\"LOW\","
                                    + "\"dorm\":\"B\",\"room\":\"" + shared + "\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.room").value(shared));
        }
        for (String bad : new String[]{"kitchen", "12", "1290", "030", "134"}) {
            mvc.perform(post("/api/requests").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Nowhere\",\"category\":\"OTHER\",\"priority\":\"LOW\","
                                    + "\"dorm\":\"B\",\"room\":\"" + bad + "\"}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.room").exists());
        }
    }

    @Test
    void onlyStudentsCreateRequests() throws Exception {
        mvc.perform(post("/api/requests").header("Authorization", login("admin@sdu.edu.kz"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"By admin\",\"category\":\"OTHER\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void assigningChecksTheSpecialtyTheWorkerAccountAndTheStateOfTheRepair() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        String student = login("yusuf.karim@sdu.edu.kz");
        long wifiRequest = json.readTree(mvc.perform(post("/api/requests").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"No Wi-Fi\",\"category\":\"WIFI\",\"priority\":\"LOW\",\"dorm\":\"B\",\"room\":\"108\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        long plumber = 0;
        for (JsonNode c : json.readTree(mvc.perform(get("/api/categories").header("Authorization", student))
                .andReturn().getResponse().getContentAsString())) {
            if (c.get("id").asText().equals("PLUMBING")) plumber = c.get("worker").get("id").asLong();
        }
        // a plumber does not fix Wi-Fi
        mvc.perform(put("/api/requests/" + wifiRequest + "/assignment").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"workerId\":" + plumber + ",\"priority\":\"HIGH\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.workerId").exists());

        // a finished repair is not handed to anybody again
        String maya = login("maya.chen@sdu.edu.kz");
        String timur = login("timur.abenov@sdu.edu.kz");
        long done = bookPlumber(maya, 12, 9);
        setStatus(timur, done, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        setStatus(timur, done, "{\"status\":\"COMPLETED\",\"note\":\"Fixed\"}").andExpect(status().isOk());
        mvc.perform(put("/api/requests/" + done + "/assignment").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"workerId\":" + plumber + ",\"priority\":\"HIGH\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anAdministratorOverridingTheStatusCannotCreateAnImpossibleState() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        long noWorker = json.readTree(mvc.perform(post("/api/requests").header("Authorization", login("lina.park@sdu.edu.kz"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Needs someone\",\"category\":\"OTHER\",\"priority\":\"LOW\",\"dorm\":\"B\",\"room\":\"203\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        // nobody works on it yet
        for (String status : new String[]{"ASSIGNED", "IN_PROGRESS", "COMPLETED"}) {
            setStatus(admin, noWorker, "{\"status\":\"" + status + "\"}").andExpect(status().isBadRequest());
        }
        // a repair is confirmed by the student with a rating, not by a drop-down
        setStatus(admin, noWorker, "{\"status\":\"CONFIRMED\"}").andExpect(status().isBadRequest());

        // sent back to work, a finished repair loses its rating
        String maya = login("maya.chen@sdu.edu.kz");
        long id = bookPlumber(maya, 12, 10);
        String timur = login("timur.abenov@sdu.edu.kz");
        setStatus(timur, id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        setStatus(timur, id, "{\"status\":\"COMPLETED\",\"note\":\"Fixed\"}").andExpect(status().isOk());
        mvc.perform(post("/api/requests/" + id + "/confirm").header("Authorization", maya)
                .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":5}")).andExpect(status().isOk());
        setStatus(admin, id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.completedAt").value(org.hamcrest.Matchers.nullValue()));
        // a request that has a worker does not go back to "New"
        setStatus(admin, id, "{\"status\":\"NEW\"}").andExpect(status().isBadRequest());
    }

    @Test
    void incidentsTakeOnlyOpenReportsAndWorkingAccounts() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        String maya = login("maya.chen@sdu.edu.kz");
        String timur = login("timur.abenov@sdu.edu.kz");
        long finished = bookPlumber(maya, 12, 11);
        setStatus(timur, finished, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        setStatus(timur, finished, "{\"status\":\"COMPLETED\",\"note\":\"Fixed\"}").andExpect(status().isOk());
        long worker = 0;
        for (JsonNode c : json.readTree(mvc.perform(get("/api/categories").header("Authorization", maya))
                .andReturn().getResponse().getContentAsString())) {
            if (c.get("id").asText().equals("PLUMBING")) worker = c.get("worker").get("id").asLong();
        }
        mvc.perform(post("/api/incidents").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Old repair\",\"location\":\"Dorm A\",\"priority\":\"LOW\",\"workerId\":" + worker
                                + ",\"requestIds\":[" + finished + "]}"))
                .andExpect(status().isBadRequest());
    }
}
