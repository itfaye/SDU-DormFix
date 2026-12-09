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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The Statistics page numbers come from the database and follow it. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class OverviewTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    private JsonNode overview() throws Exception {
        return json.readTree(mvc.perform(get("/api/admin/overview").header("Authorization", login("admin@sdu.edu.kz")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void totalsAreConsistentAndGrowWhenARequestIsCreated() throws Exception {
        JsonNode before = overview();
        assertEquals(before.get("users").asLong(), before.get("students").asLong() + before.get("workers").asLong() + before.get("admins").asLong());
        assertEquals(before.get("requests").asLong(), before.get("active").asLong() + before.get("finished").asLong());
        assertTrue(before.get("workerLoad").size() >= 7);

        mvc.perform(post("/api/requests").header("Authorization", login("maya.chen@sdu.edu.kz")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Lamp\",\"category\":\"ELECTRICITY\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated());
        JsonNode after = overview();
        assertEquals(before.get("requests").asLong() + 1, after.get("requests").asLong());
        assertEquals(before.get("awaiting").asLong() + 1, after.get("awaiting").asLong());
        assertEquals(before.get("byCategory").get("ELECTRICITY").asLong() + 1, after.get("byCategory").get("ELECTRICITY").asLong());
    }

    @Test
    void onlyAdministratorsSeeIt() throws Exception {
        mvc.perform(get("/api/admin/overview").header("Authorization", login("maya.chen@sdu.edu.kz"))).andExpect(status().isForbidden());
    }

    @Test
    void periodStatsHaveCreatedAndResolvedPerDay() throws Exception {
        JsonNode s = json.readTree(mvc.perform(get("/api/admin/stats?days=14").header("Authorization", login("admin@sdu.edu.kz")))
                .andReturn().getResponse().getContentAsString());
        assertEquals(14, s.get("perDay").size());
        assertEquals(14, s.get("resolvedPerDay").size());
    }
}
