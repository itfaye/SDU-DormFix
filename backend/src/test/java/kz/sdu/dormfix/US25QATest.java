package kz.sdu.dormfix;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * US25 / FR-ANL-01 acceptance scenarios: the administrator sees request counts, the most common categories
 * and the average repair time, all calculated from the stored requests, and can export them as CSV.
 * Uses the same context as {@link DormFixApplicationTests}, so it runs on the same demo data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class US25QATest {

    @Autowired MockMvc mvc;
    @org.springframework.boot.test.mock.mockito.MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;
    @Autowired ObjectMapper json;

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private JsonNode stats(String admin, int days) throws Exception {
        return json.readTree(mvc.perform(get("/api/admin/stats?days=" + days).header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private static long sum(JsonNode map) {
        long total = 0;
        for (JsonNode v : map) total += v.asLong();
        return total;
    }

    private void createRequest(String student, String title, String category) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("title", title, "category", category,
                "priority", "LOW", "dorm", "A", "room", "214"));
        mvc.perform(post("/api/requests").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
    }

    @Test
    void theNumbersOnTheStatisticsPageAddUp() throws Exception {
        JsonNode s = stats(login("admin@sdu.edu.kz"), 30);
        assertTrue(s.get("submitted").asLong() > 0, "the demo data has requests");
        assertEquals(s.get("submitted").asLong(), sum(s.get("byCategory")), "categories cover every request");
        assertEquals(s.get("submitted").asLong(), sum(s.get("byStatus")), "statuses cover every request");
        assertEquals(30, s.get("perDay").size(), "one bar per day");
        long perDay = 0;
        for (JsonNode d : s.get("perDay")) perDay += d.get("count").asLong();
        assertEquals(s.get("submitted").asLong(), perDay, "the daily bars add up to the total");
        assertEquals(s.get("resolved").asLong(), s.get("completed").asLong() + s.get("confirmed").asLong());
        double rate = s.get("resolutionRate").asDouble();
        assertTrue(rate >= 0 && rate <= 1, "resolution rate is a share");
    }

    @Test
    void aNewRequestShowsUpInTheCountsAndInItsCategory() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        JsonNode before = stats(admin, 7);
        createRequest(login("maya.chen@sdu.edu.kz"), "Chair leg is broken", "FURNITURE");
        JsonNode after = stats(admin, 7);

        assertEquals(before.get("submitted").asLong() + 1, after.get("submitted").asLong());
        assertEquals(before.at("/byCategory/FURNITURE").asLong() + 1, after.at("/byCategory/FURNITURE").asLong());
    }

    @Test
    void averageRepairTimeAndRatingComeFromResolvedRequestsOnly() throws Exception {
        JsonNode s = stats(login("admin@sdu.edu.kz"), 90);
        if (s.get("resolved").asLong() > 0) {
            assertFalse(s.get("avgResolutionHours").isNull(), "there are resolved requests, so there is an average");
            assertTrue(s.get("avgResolutionHours").asDouble() >= 0);
        } else {
            assertTrue(s.get("avgResolutionHours").isNull(), "no resolved requests, no average");
        }
        for (JsonNode h : s.get("avgHoursByCategory")) assertTrue(h.asDouble() >= 0);
        if (s.get("ratedCount").asLong() > 0) {
            double rating = s.get("avgRating").asDouble();
            assertTrue(rating >= 1 && rating <= 5, "ratings are 1 to 5 stars");
        }
    }

    @Test
    void thePeriodIsKeptInsideSensibleLimits() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        assertEquals(1, stats(admin, 0).get("perDay").size(), "at least one day");
        assertEquals(365, stats(admin, 5000).get("perDay").size(), "at most one year");
        assertTrue(stats(admin, 7).get("submitted").asLong() <= stats(admin, 90).get("submitted").asLong(),
                "a longer period never shows fewer requests");
    }

    @Test
    void everyWorkerRowCountsOnlyTheirOwnRequests() throws Exception {
        JsonNode s = stats(login("admin@sdu.edu.kz"), 90);
        assertTrue(s.get("workers").size() > 0);
        long assigned = 0;
        for (JsonNode w : s.get("workers")) {
            assertTrue(w.get("resolved").asLong() <= w.get("assigned").asLong(), "cannot finish more than was assigned");
            assigned += w.get("assigned").asLong();
        }
        assertTrue(assigned <= s.get("submitted").asLong(), "worker totals never exceed all requests");
    }

    @Test
    void onlyAdministratorsSeeStatisticsAndExports() throws Exception {
        for (String email : new String[]{"maya.chen@sdu.edu.kz", "timur.abenov@sdu.edu.kz"}) {
            String token = login(email);
            for (String path : new String[]{"/api/admin/stats", "/api/admin/stats/export", "/api/admin/students/export"}) {
                mvc.perform(get(path).header("Authorization", token)).andExpect(status().isForbidden());
            }
        }
        mvc.perform(get("/api/admin/stats/export")).andExpect(status().isUnauthorized());
    }

    @Test
    void theRequestReportIsAnExcelFriendlyCsvFile() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        var res = mvc.perform(get("/api/admin/stats/export?days=30").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("dormfix-report-30-days.csv")))
                .andReturn().getResponse();
        assertTrue(res.getContentType().startsWith("text/csv"));
        String csv = res.getContentAsString(StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("﻿Number,Title,Category,Dorm,Room,Priority,Status,Reporter,Worker,Created,Visit,Hours to complete,Rating"),
                "BOM and header row");
        long rows = csv.lines().count() - 1;
        assertEquals(stats(admin, 30).get("submitted").asLong(), rows, "one row per request in the period");
    }

    @Test
    void textThatLooksLikeAFormulaIsNotExecutedByTheSpreadsheet() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        createRequest(login("lina.park@sdu.edu.kz"), "=HYPERLINK(evil)", "OTHER");
        String csv = mvc.perform(get("/api/admin/stats/export?days=7").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(csv.contains("\"'=HYPERLINK(evil)\""), "the cell starts with an apostrophe");
        assertFalse(csv.contains("\"=HYPERLINK"), "no cell starts with a bare formula");
    }

    @Test
    void theStudentDirectoryCanBeExported() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        var res = mvc.perform(get("/api/admin/students/export").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("dormfix-students.csv")))
                .andReturn().getResponse();
        String csv = res.getContentAsString(StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("﻿Name,E-mail,Dorm,Room,Active requests,All requests,Account"));
        assertTrue(csv.contains("\"maya.chen@sdu.edu.kz\""));
        JsonNode students = json.readTree(mvc.perform(get("/api/admin/students").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString());
        assertEquals(students.size(), csv.lines().count() - 1, "one row per student");
        assertFalse(csv.contains("admin@sdu.edu.kz"), "staff accounts are not in the student list");
    }
}
