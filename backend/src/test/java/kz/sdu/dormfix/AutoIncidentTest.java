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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US26 as written: "I have this problem too" without a duplicate request, plus automatic grouping of duplicates. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AutoIncidentTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    /** Registers a new student living in the given dormitory (women A/B, men C/D); returns the bearer token. */
    private String student(String dorm) throws Exception {
        String email = "s" + UUID.randomUUID().toString().substring(0, 8) + "@sdu.edu.kz";
        String gender = dorm.equals("A") || dorm.equals("B") ? "FEMALE" : "MALE";
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Test Student\",\"email\":\"" + email + "\",\"password\":\"secret-pass-1\","
                                + "\"dorm\":\"" + dorm + "\",\"room\":\"301\",\"gender\":\"" + gender + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private JsonNode report(String token, String category, String dorm) throws Exception {
        return json.readTree(mvc.perform(post("/api/requests").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Problem\",\"category\":\"" + category + "\",\"priority\":\"MEDIUM\",\"dorm\":\"" + dorm + "\",\"room\":\"301\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode similar(String token, String category) throws Exception {
        return json.readTree(mvc.perform(get("/api/known-problems/similar?category=" + category).header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private int requestCount(String token) throws Exception {
        return json.readTree(mvc.perform(get("/api/requests").header("Authorization", token)).andReturn().getResponse().getContentAsString()).size();
    }

    @Test
    void aNeighboursReportIsOfferedAndJoiningCreatesNoRequest() throws Exception {
        // cleaning in dormitory B is used only here (other tests share this database and run in any order)
        String first = student("B");
        report(first, "CLEANING", "B");
        String second = student("B");
        JsonNode found = similar(second, "CLEANING");
        assertTrue(found.size() >= 1);
        JsonNode item = found.get(0);
        assertEquals("REQUEST", item.get("kind").asText());
        assertFalse(item.toString().contains("Test Student"), "the neighbour is not named");

        int before = requestCount(second);
        mvc.perform(post("/api/known-problems/requests/" + item.get("id").asLong() + "/same").header("Authorization", second))
                .andExpect(status().isOk()).andExpect(jsonPath("$.joined").value(true)).andExpect(jsonPath("$.kind").value("INCIDENT"));
        assertEquals(before, requestCount(second), "no duplicate request");
        // asking again keeps one link
        mvc.perform(post("/api/known-problems/requests/" + item.get("id").asLong() + "/same").header("Authorization", second))
                .andExpect(status().isOk()).andExpect(jsonPath("$.joined").value(true));
        JsonNode again = similar(second, "CLEANING");
        assertEquals("INCIDENT", again.get(0).get("kind").asText());
        assertTrue(again.get(0).get("joined").asBoolean());
    }

    @Test
    void roomSpecificCategoriesAndOtherDormitoriesAreNeverOffered() throws Exception {
        String a = student("A");
        report(a, "FURNITURE", "A");
        String other = student("A");
        assertEquals(0, similar(other, "FURNITURE").size(), "a broken desk is not a shared problem");
        String c = student("C");
        assertEquals(0, similar(c, "FURNITURE").size());
        mvc.perform(get("/api/known-problems/similar?category=WIFI").header("Authorization", login("admin@sdu.edu.kz")))
                .andExpect(status().isForbidden());
    }

    @Test
    void theThirdSimilarReportMakesAnIncidentAutomatically() throws Exception {
        // dormitory D heating is used only here
        String[] tokens = new String[3];
        JsonNode last = null;
        for (int i = 0; i < 3; i++) {
            tokens[i] = student("D");
            last = report(tokens[i], "HEATING", "D");
        }
        assertFalse(last.get("incidentCode").isNull(), "the report was grouped");
        JsonNode firstNow = json.readTree(mvc.perform(get("/api/requests").header("Authorization", tokens[0]))
                .andReturn().getResponse().getContentAsString()).get(0);
        assertEquals(last.get("incidentCode").asText(), firstNow.get("incidentCode").asText(), "all three share one incident");

        // a fourth report joins it instead of starting another
        String fourth = student("D");
        assertEquals(last.get("incidentCode").asText(), report(fourth, "HEATING", "D").get("incidentCode").asText());

        // administrators were told and the incident waits for a worker
        JsonNode incidents = json.readTree(mvc.perform(get("/api/incidents").header("Authorization", login("admin@sdu.edu.kz")))
                .andReturn().getResponse().getContentAsString());
        JsonNode inc = null;
        for (JsonNode i : incidents) if (i.get("code").asText().equals(last.get("incidentCode").asText())) inc = i;
        assertNotNull(inc);
        assertTrue(inc.get("auto").asBoolean());
        assertEquals(4, inc.get("requests").size());
        if (inc.get("worker").isNull()) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/incidents/" + inc.get("id").asLong() + "/status")
                            .header("Authorization", login("admin@sdu.edu.kz")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"IN_PROGRESS\"}"))
                    .andExpect(status().isBadRequest());
        }
    }
}
