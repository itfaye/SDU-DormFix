package kz.sdu.dormfix;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A campus notice is kept in the notice list and reaches students and workers as a notification. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class NoticeTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean kz.sdu.dormfix.auth.AuthProvider sduPortal;

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    @Test
    void aNoticeStaysInTheListAndArrivesAsANotification() throws Exception {
        String title = "Water off " + UUID.randomUUID();
        mvc.perform(post("/api/notices").header("Authorization", login("admin@sdu.edu.kz")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"body\":\"Tomorrow 10:00-12:00\"}"))
                .andExpect(status().isCreated());

        for (String who : new String[]{"maya.chen@sdu.edu.kz", "alex.morgan@sdu.edu.kz"}) {
            String token = login(who);
            mvc.perform(get("/api/notices").header("Authorization", token))
                    .andExpect(jsonPath("$[?(@.title=='" + title + "')]").isNotEmpty());
            mvc.perform(get("/api/notifications").header("Authorization", token))
                    .andExpect(jsonPath("$[?(@.title=='Campus notice: " + title + "')]").isNotEmpty());
        }
    }

    @Test
    void onlyAdministratorsPublishNotices() throws Exception {
        mvc.perform(post("/api/notices").header("Authorization", login("maya.chen@sdu.edu.kz")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"body\":\"y\"}"))
                .andExpect(status().isForbidden());
    }
}
