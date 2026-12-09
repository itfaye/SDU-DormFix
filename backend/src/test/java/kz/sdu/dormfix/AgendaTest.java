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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The worker's own schedule: what, when, where; reminders; changes by the administrator. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AgendaTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired kz.sdu.dormfix.service.VisitReminderService reminders;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private static final int[] HOURS = {9, 10, 11, 12, 14, 15, 16, 17};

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

    private String student() throws Exception {
        String email = "ag" + UUID.randomUUID().toString().substring(0, 8) + "@sdu.edu.kz";
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Agenda Student\",\"email\":\"" + email + "\",\"password\":\"secret-pass-1\","
                                + "\"dorm\":\"A\",\"room\":\"203\",\"gender\":\"FEMALE\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    /** Books a furniture visit with the given worker on a day far enough ahead; returns the request id. */
    private long book(String student, long worker, LocalDate date, int hour) throws Exception {
        String body = mvc.perform(post("/api/requests").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Desk is broken\",\"description\":\"Leg came off\",\"category\":\"OTHER\",\"priority\":\"MEDIUM\","
                                + "\"dorm\":\"A\",\"room\":\"203\",\"workerId\":" + worker + ",\"visitDate\":\"" + date + "\",\"visitHour\":" + hour + "}"))
                .andDo(r -> { if (r.getResponse().getStatus() != 201) System.out.println("BOOKFAIL " + r.getResponse().getContentAsString()); })
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private JsonNode agenda(String worker, LocalDate from, LocalDate to) throws Exception {
        return json.readTree(mvc.perform(get("/api/worker/agenda?from=" + from + "&to=" + to).header("Authorization", worker))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode find(JsonNode agenda, long id) {
        for (JsonNode i : agenda.get("items")) if (i.get("id").asLong() == id) return i;
        return null;
    }

    /** A date and an hour nobody else in the shared test database uses for this worker. */
    private LocalDate freeDay(long worker, int[] hourOut) throws Exception {
        for (int d = 6; d <= 13; d++) {
            LocalDate date = LocalDate.now().plusDays(d);
            JsonNode slots = json.readTree(mvc.perform(get("/api/workers/" + worker + "/slots?date=" + date).header("Authorization", login("admin@sdu.edu.kz")))
                    .andReturn().getResponse().getContentAsString());
            for (int h : HOURS) {
                boolean taken = false;
                for (JsonNode u : slots.get("booked")) if (u.asInt() == h) taken = true;
                if (!taken) { hourOut[0] = h; return date; }
            }
        }
        throw new AssertionError("no free slot");
    }

    @Test
    void aWorkerSeesTheVisitWithPlaceReporterAndComments() throws Exception {
        String workerToken = login("marat.zhumabekov@sdu.edu.kz");
        long timur = idOf("marat.zhumabekov@sdu.edu.kz");
        int[] h = new int[1];
        LocalDate date = freeDay(timur, h);
        String st = student();
        long id = book(st, timur, date, h[0]);
        mvc.perform(post("/api/requests/" + id + "/updates").header("Authorization", st).contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"Please knock twice\"}")).andExpect(status().isCreated());

        JsonNode a = agenda(workerToken, date, date);
        JsonNode item = find(a, id);
        assertNotNull(item);
        assertEquals(h[0], item.get("hour").asInt());
        assertEquals(h[0] + 1, item.get("endHour").asInt());
        assertEquals("ASSIGNED", item.get("status").asText());
        assertEquals(2, item.get("floor").asInt());
        assertTrue(item.get("address").asText().contains("Dorm A") && item.get("address").asText().contains("Room 203"));
        assertEquals("Agenda Student", item.get("reporterName").asText());
        assertEquals("Leg came off", item.get("description").asText());
        assertTrue(item.get("comments").toString().contains("Please knock twice"));

        // nobody else sees it, and the period is respected
        assertNull(find(agenda(login("daniel.kim@sdu.edu.kz"), date, date), id));
        assertNull(find(agenda(workerToken, date.plusDays(1), date.plusDays(2)), id));
        // students have no agenda
        mvc.perform(get("/api/worker/agenda?from=" + date + "&to=" + date).header("Authorization", st)).andExpect(status().isForbidden());
        mvc.perform(get("/api/worker/agenda?from=" + date + "&to=" + date.minusDays(1)).header("Authorization", workerToken)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/worker/agenda?from=" + date + "&to=" + date.plusDays(200)).header("Authorization", workerToken)).andExpect(status().isBadRequest());
    }

    @Test
    void theAdministratorMovesAVisitAndTheAgendasFollow() throws Exception {
        String timurToken = login("marat.zhumabekov@sdu.edu.kz");
        String danielToken = login("daniel.kim@sdu.edu.kz");
        long timur = idOf("marat.zhumabekov@sdu.edu.kz");
        long daniel = idOf("daniel.kim@sdu.edu.kz");
        int[] h = new int[1];
        LocalDate date = freeDay(timur, h);
        long id = book(student(), timur, date, h[0]);
        String admin = login("admin@sdu.edu.kz");

        // a new time for the same worker: the old entry goes, the new one appears, and he is told
        int[] h2 = new int[1];
        LocalDate date2 = LocalDate.now().plusDays(date.equals(LocalDate.now().plusDays(12)) ? 11 : 12);
        h2[0] = h[0] == 16 ? 15 : 16;
        mvc.perform(put("/api/requests/" + id + "/assignment").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"workerId\":" + timur + ",\"visitDate\":\"" + date2 + "\",\"visitHour\":" + h2[0] + "}")).andExpect(status().isOk());
        assertNull(find(agenda(timurToken, date, date), id));
        assertEquals(h2[0], find(agenda(timurToken, date2, date2), id).get("hour").asInt());
        assertTrue(mvc.perform(get("/api/notifications").header("Authorization", timurToken)).andReturn().getResponse().getContentAsString()
                .contains("Visit rescheduled"));

        // another worker takes it over: it leaves the first agenda and enters the second
        mvc.perform(put("/api/requests/" + id + "/assignment").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"workerId\":" + daniel + ",\"visitDate\":\"" + date2 + "\",\"visitHour\":" + h2[0] + "}")).andExpect(status().isOk());
        assertNull(find(agenda(timurToken, date2, date2), id));
        assertNotNull(find(agenda(danielToken, date2, date2), id));
    }

    @Test
    void aVisitIsAnnouncedOnceDuringTheHourBefore() throws Exception {
        long timur = idOf("marat.zhumabekov@sdu.edu.kz");
        int[] h = new int[1];
        LocalDate date = freeDay(timur, h);
        long id = book(student(), timur, date, h[0]);
        String timurToken = login("marat.zhumabekov@sdu.edu.kz");

        reminders.remind(date, h[0] - 3); // too early for this visit: it must still be announced later
        int sent = reminders.remind(date, h[0] - 1);
        assertTrue(sent >= 1);
        String inbox = mvc.perform(get("/api/notifications").header("Authorization", timurToken)).andReturn().getResponse().getContentAsString();
        assertTrue(inbox.contains(String.format("Visit at %02d:00", h[0])));
        assertEquals(0, reminders.remind(date, h[0] - 1), "only once");
        assertNotNull(find(agenda(timurToken, date, date), id));
    }

    @Test
    void aWorkerCanSayHeCannotComeAndTheOfficeAndStudentAreTold() throws Exception {
        String workerToken = login("marat.zhumabekov@sdu.edu.kz");
        long marat = idOf("marat.zhumabekov@sdu.edu.kz");
        int[] h = new int[1];
        LocalDate date = freeDay(marat, h);
        String st = student();
        long id = book(st, marat, date, h[0]);
        // a reason is required, strangers cannot do it, students cannot do it
        mvc.perform(post("/api/requests/" + id + "/decline-visit").header("Authorization", workerToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/requests/" + id + "/decline-visit").header("Authorization", login("daniel.kim@sdu.edu.kz"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"sick\"}")).andExpect(status().isNotFound());
        mvc.perform(post("/api/requests/" + id + "/decline-visit").header("Authorization", st)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"sick\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/requests/" + id + "/decline-visit").header("Authorization", workerToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Training at the office\"}")).andExpect(status().isOk());
        // the reason is in the comments the worker sees in his agenda, and both sides were notified
        assertTrue(find(agenda(workerToken, date, date), id).get("comments").toString().contains("Training at the office"));
        assertTrue(mvc.perform(get("/api/notifications").header("Authorization", st)).andReturn().getResponse().getContentAsString().contains("The visit may be moved"));
        assertTrue(mvc.perform(get("/api/notifications").header("Authorization", login("admin@sdu.edu.kz"))).andReturn().getResponse().getContentAsString().contains("Worker can't come"));
        // the assignment is unchanged
        assertNotNull(find(agenda(workerToken, date, date), id));
    }

    @Test
    void theAgendaIsAlsoACalendarFile() throws Exception {
        String workerToken = login("marat.zhumabekov@sdu.edu.kz");
        long marat = idOf("marat.zhumabekov@sdu.edu.kz");
        int[] h = new int[1];
        LocalDate date = freeDay(marat, h);
        long id = book(student(), marat, date, h[0]);
        var res = mvc.perform(get("/api/worker/agenda.ics").header("Authorization", workerToken)).andExpect(status().isOk()).andReturn().getResponse();
        String ics = res.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(res.getContentType().startsWith("text/calendar"));
        assertTrue(ics.startsWith("BEGIN:VCALENDAR") && ics.trim().endsWith("END:VCALENDAR"));
        assertTrue(ics.contains("UID:visit-" + id + "@dormfix.sdu"));
        assertTrue(ics.contains("Dorm A") && ics.contains("TRIGGER:-PT30M"));
        mvc.perform(get("/api/worker/agenda.ics").header("Authorization", student())).andExpect(status().isForbidden());
    }
}
