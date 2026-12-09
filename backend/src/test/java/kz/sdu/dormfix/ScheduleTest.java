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

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The team schedule: week view, time off, bookings that respect it, and deleting one's own notifications. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class ScheduleTest {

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

    private long idOf(String email) throws Exception {
        return json.readTree(mvc.perform(get("/api/auth/me").header("Authorization", login(email)))
                .andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private ResultActions block(long worker, LocalDate date, String hours, boolean blocked) throws Exception {
        return mvc.perform(put("/api/workers/" + worker + "/blocks").header("Authorization", admin())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\":\"" + date + "\",\"hours\":" + hours + ",\"blocked\":" + blocked + "}"));
    }

    private JsonNode day(long worker, LocalDate date) throws Exception {
        JsonNode week = json.readTree(mvc.perform(get("/api/workers/" + worker + "/week").header("Authorization", admin()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        for (JsonNode d : week.get("days")) if (d.get("date").asText().equals(date.toString())) return d;
        throw new AssertionError("day not in week");
    }

    private String state(JsonNode day, int hour) {
        for (JsonNode s : day.get("slots")) if (s.get("hour").asInt() == hour) return s.get("state").asText();
        throw new AssertionError("no slot");
    }

    private LocalDate later() { return LocalDate.now().plusDays(5); }

    @Test
    void theWeekShowsEveryHourAndTheOverviewEveryWorker() throws Exception {
        long timur = idOf("timur.abenov@sdu.edu.kz");
        JsonNode d = day(timur, later());
        assertEquals(8, d.get("slots").size());
        mvc.perform(get("/api/workers/overview").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].days.length()").value(7))
                .andExpect(jsonPath("$[0].weekFree").isNumber());
    }

    @Test
    void anAdministratorBlocksAndReleasesHours() throws Exception {
        long worker = idOf("daniel.kim@sdu.edu.kz");
        LocalDate date = later();
        block(worker, date, "[10,11]", true).andExpect(status().isOk()).andExpect(jsonPath("$.changed").value(2));
        assertEquals("BLOCKED", state(day(worker, date), 10));
        // the booking form no longer offers those hours
        mvc.perform(get("/api/workers/" + worker + "/slots?date=" + date).header("Authorization", login("maya.chen@sdu.edu.kz")))
                .andExpect(jsonPath("$.booked[?(@==10)]").isNotEmpty());
        block(worker, date, "[10,11]", false).andExpect(status().isOk()).andExpect(jsonPath("$.changed").value(2));
        assertEquals("FREE", state(day(worker, date), 10));
    }

    @Test
    void aBlockedHourCannotBeBookedByAStudentOrAnAdministrator() throws Exception {
        long worker = idOf("daniel.kim@sdu.edu.kz");
        LocalDate date = later().plusDays(1);
        block(worker, date, "[14]", true).andExpect(status().isOk());
        mvc.perform(post("/api/requests").header("Authorization", login("maya.chen@sdu.edu.kz")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Wifi\",\"category\":\"WIFI\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"101\","
                                + "\"workerId\":" + worker + ",\"visitDate\":\"" + date + "\",\"visitHour\":14}"))
                .andExpect(status().isConflict());
        block(worker, date, "[14]", false).andExpect(status().isOk());
    }

    @Test
    void bookedHoursAreNotBlockedAndComeBackAsSkipped() throws Exception {
        long worker = idOf("daniel.kim@sdu.edu.kz");
        LocalDate date = LocalDate.now().plusDays(4);
        mvc.perform(post("/api/requests").header("Authorization", login("maya.chen@sdu.edu.kz")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Wifi\",\"category\":\"WIFI\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"101\","
                                + "\"workerId\":" + worker + ",\"visitDate\":\"" + date + "\",\"visitHour\":15}"))
                .andExpect(status().isCreated());
        block(worker, date, "[15,16]", true).andExpect(jsonPath("$.changed").value(1)).andExpect(jsonPath("$.skipped[0]").value(15));
        JsonNode d = day(worker, date);
        assertEquals("BOOKED", state(d, 15));
        assertEquals("BLOCKED", state(d, 16));
        block(worker, date, "[16]", false).andExpect(status().isOk());
    }

    @Test
    void onlyAdministratorsManageTheSchedule() throws Exception {
        long worker = idOf("daniel.kim@sdu.edu.kz");
        for (String who : new String[]{"maya.chen@sdu.edu.kz", "daniel.kim@sdu.edu.kz"}) {
            String t = login(who);
            mvc.perform(get("/api/workers/overview").header("Authorization", t)).andExpect(status().isForbidden());
            mvc.perform(get("/api/workers/" + worker + "/week").header("Authorization", t)).andExpect(status().isForbidden());
            mvc.perform(put("/api/workers/" + worker + "/blocks").header("Authorization", t).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"date\":\"" + later() + "\",\"hours\":[9],\"blocked\":true}")).andExpect(status().isForbidden());
        }
    }

    @Test
    void usersDeleteOnlyTheirOwnNotifications() throws Exception {
        String maya = login("maya.chen@sdu.edu.kz");
        String priya = login("priya.nair@sdu.edu.kz");
        // a campus notice reaches everybody
        mvc.perform(post("/api/notices").header("Authorization", admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Water off\",\"body\":\"Tonight\"}")).andExpect(status().isCreated());
        JsonNode mine = json.readTree(mvc.perform(get("/api/notifications").header("Authorization", maya)).andReturn().getResponse().getContentAsString());
        JsonNode hers = json.readTree(mvc.perform(get("/api/notifications").header("Authorization", priya)).andReturn().getResponse().getContentAsString());
        long herId = hers.get(0).get("id").asLong();
        long myId = mine.get(0).get("id").asLong();

        // somebody else's id is ignored
        mvc.perform(post("/api/notifications/delete").header("Authorization", maya).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[" + herId + "]}")).andExpect(jsonPath("$.count").value(0));
        assertTrue(json.readTree(mvc.perform(get("/api/notifications").header("Authorization", priya)).andReturn().getResponse().getContentAsString()).size() > 0);

        mvc.perform(post("/api/notifications/delete").header("Authorization", maya).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[" + myId + "]}")).andExpect(jsonPath("$.count").value(1));
        mvc.perform(post("/api/notifications/delete").header("Authorization", maya).contentType(MediaType.APPLICATION_JSON)
                .content("{\"all\":true}")).andExpect(status().isOk());
        mvc.perform(get("/api/notifications").header("Authorization", maya)).andExpect(jsonPath("$").isEmpty());
        assertTrue(json.readTree(mvc.perform(get("/api/notifications").header("Authorization", priya)).andReturn().getResponse().getContentAsString()).size() > 0);
    }
}
