package kz.sdu.dormfix;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The Excel report: three readable sheets, one row per request, text never turns into a formula. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class ReportExportTest {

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
    void theWorkbookHasASummaryTheRequestsAndTheWorkers() throws Exception {
        String admin = login("admin@sdu.edu.kz");
        mvc.perform(post("/api/requests").header("Authorization", login("maya.chen@sdu.edu.kz")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"=HYPERLINK(evil)\",\"category\":\"OTHER\",\"priority\":\"LOW\",\"dorm\":\"A\",\"room\":\"101\"}"))
                .andExpect(status().isCreated());
        var res = mvc.perform(get("/api/admin/stats/export.xlsx?days=30").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertTrue(res.getContentType().contains("spreadsheetml"));
        assertTrue(res.getHeader("Content-Disposition").contains("dormfix-report-30-days.xlsx"));

        long submitted = json.readTree(mvc.perform(get("/api/admin/stats?days=30").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString()).get("submitted").asLong();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(res.getContentAsByteArray()))) {
            assertEquals("Summary", wb.getSheetAt(0).getSheetName());
            Sheet requests = wb.getSheet("Requests");
            assertNotNull(wb.getSheet("Workers"));
            assertEquals("Title", requests.getRow(0).getCell(1).getStringCellValue());
            assertEquals(submitted, requests.getLastRowNum(), "one row per request under the header");
            boolean found = false;
            for (int r = 1; r <= requests.getLastRowNum(); r++) {
                var c = requests.getRow(r).getCell(1);
                if (c.getStringCellValue().equals("=HYPERLINK(evil)")) {
                    found = true;
                    assertEquals(org.apache.poi.ss.usermodel.CellType.STRING, c.getCellType(), "plain text, not a formula");
                }
            }
            assertTrue(found);
        }
    }

    @Test
    void onlyAdministratorsCanDownloadIt() throws Exception {
        mvc.perform(get("/api/admin/stats/export.xlsx").header("Authorization", login("maya.chen@sdu.edu.kz"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/stats/export.xlsx")).andExpect(status().isUnauthorized());
    }

    @Test
    void theStudentDirectoryIsAFormattedSheetOnlyAdministratorsGet() throws Exception {
        var res = mvc.perform(get("/api/admin/students/export.xlsx").header("Authorization", login("admin@sdu.edu.kz")))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertTrue(res.getHeader("Content-Disposition").contains("dormfix-students.xlsx"));
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(res.getContentAsByteArray()))) {
            Sheet sh = wb.getSheet("Students");
            assertEquals("Name", sh.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Account", sh.getRow(0).getCell(6).getStringCellValue());
            assertTrue(sh.getLastRowNum() >= 1);
        }
        mvc.perform(get("/api/admin/students/export.xlsx").header("Authorization", login("maya.chen@sdu.edu.kz"))).andExpect(status().isForbidden());
    }
}
