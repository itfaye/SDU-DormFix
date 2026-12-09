package kz.sdu.dormfix.service;

import kz.sdu.dormfix.domain.Category;
import kz.sdu.dormfix.domain.MaintenanceRequest;
import kz.sdu.dormfix.domain.RequestStatus;
import kz.sdu.dormfix.dto.Dtos.StatsDto;
import kz.sdu.dormfix.dto.Dtos.WorkerStats;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The administrator's report as an Excel workbook that is readable straight away:
 * a summary sheet with the key figures, a formatted table of requests and a sheet with the workers.
 * (A CSV opens as one unreadable column in Excel with some regional settings, which is why this exists.)
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm");

    private final AdminService admin;
    private final MaintenanceRequestRepository requests;
    private final BookingRules rules;

    public ReportService(AdminService admin, MaintenanceRequestRepository requests, BookingRules rules) {
        this.admin = admin;
        this.requests = requests;
        this.rules = rules;
    }

    public byte[] workbook(int days) {
        days = Math.max(1, Math.min(days, 365));
        StatsDto s = admin.stats(days);
        ZoneId zone = rules.zone();
        LocalDate first = rules.today().minusDays(days - 1L);
        List<MaintenanceRequest> list = requests.findByCreatedAtGreaterThanEqual(first.atStartOfDay(zone).toInstant()).stream()
                .sorted(Comparator.comparing(MaintenanceRequest::getCreatedAt).reversed()).toList();

        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles st = new Styles(wb);
            summary(wb, st, s, first, zone);
            requestsSheet(wb, st, list, zone);
            workersSheet(wb, st, s);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The student directory as one formatted sheet (header filter, frozen header, coloured account column). */
    public byte[] studentsWorkbook() {
        List<kz.sdu.dormfix.dto.Dtos.StudentDto> list = admin.students();
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles st = new Styles(wb);
            Sheet sh = wb.createSheet("Students");
            String[] head = {"Name", "E-mail", "Dorm", "Room", "Active requests", "All requests", "Account"};
            int[] widths = {26, 34, 8, 8, 14, 12, 14};
            Row h = sh.createRow(0);
            for (int i = 0; i < head.length; i++) {
                cell(h, i, head[i], st.header);
                sh.setColumnWidth(i, widths[i] * 256);
            }
            h.setHeightInPoints(32);
            int r = 1;
            for (var s : list) {
                Row row = sh.createRow(r++);
                cell(row, 0, s.fullName(), st.cell);
                cell(row, 1, s.email(), st.cell);
                cell(row, 2, s.dorm(), st.center);
                cell(row, 3, s.room(), st.center);
                num(row, 4, s.activeRequests(), st.centerNum);
                num(row, 5, s.totalRequests(), st.centerNum);
                cell(row, 6, s.active() ? "Active" : "Deactivated", s.active() ? st.statusStyle(RequestStatus.COMPLETED) : st.statusStyle(RequestStatus.IN_PROGRESS));
            }
            sh.createFreezePane(0, 1);
            if (!list.isEmpty()) sh.setAutoFilter(new CellRangeAddress(0, list.size(), 0, head.length - 1));
            else text(sh, 2, 0, "There are no students yet.", st.note);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---------- sheets ----------

    private void summary(XSSFWorkbook wb, Styles st, StatsDto s, LocalDate first, ZoneId zone) {
        Sheet sh = wb.createSheet("Summary");
        sh.setDisplayGridlines(false);
        sh.setColumnWidth(0, 34 * 256);
        sh.setColumnWidth(1, 18 * 256);
        sh.setColumnWidth(2, 40 * 256);
        int r = 0;
        text(sh, r++, 0, "SDU DormFix · Maintenance report", st.title);
        text(sh, r++, 0, "Period: " + first + " – " + rules.today() + " (" + s.days() + " days)", st.note);
        text(sh, r++, 0, "Created: " + STAMP.format(Instant.now().atZone(zone)), st.note);
        r++;

        text(sh, r++, 0, "Key figures", st.section);
        r = kv(sh, st, r, "Requests submitted", s.submitted(), "New requests in the period");
        r = kv(sh, st, r, "Resolved requests", s.resolved(), s.completed() + " completed, " + s.confirmed() + " confirmed by the student");
        r = kv(sh, st, r, "Resolution rate", s.resolutionRate(), "Share of the submitted requests that are resolved", st.percent);
        r = kv(sh, st, r, "Average repair time (hours)", s.avgResolutionHours() == null ? null : round1(s.avgResolutionHours()), "From the report to completed");
        r = kv(sh, st, r, "Average rating (1–5)", s.avgRating() == null ? null : round1(s.avgRating()), s.ratedCount() + " rated repairs");
        r++;

        text(sh, r++, 0, "Requests by status", st.section);
        header(sh, st, r++, "Status", "Requests");
        for (Map.Entry<RequestStatus, Long> e : s.byStatus().entrySet()) {
            r = row2(sh, st, r, e.getKey().getLabel(), e.getValue());
        }
        r++;
        text(sh, r++, 0, "Requests by category", st.section);
        header(sh, st, r++, "Category", "Requests", "Average repair time (hours)");
        for (Category c : Category.values()) {
            Row row = sh.createRow(r++);
            cell(row, 0, c.getLabel(), st.cell);
            num(row, 1, s.byCategory().getOrDefault(c, 0L), st.cell);
            Double h = s.avgHoursByCategory().get(c);
            if (h == null) cell(row, 2, "–", st.cell); else num(row, 2, round1(h), st.decimal);
        }
    }

    private void requestsSheet(XSSFWorkbook wb, Styles st, List<MaintenanceRequest> list, ZoneId zone) {
        Sheet sh = wb.createSheet("Requests");
        String[] head = {"№", "Title", "Category", "Dorm", "Room", "Priority", "Status", "Student", "Worker",
                "Created", "Visit", "Hours to complete", "Rating (1–5)"};
        int[] widths = {9, 34, 16, 7, 8, 11, 14, 24, 22, 17, 17, 12, 10};
        Row h = sh.createRow(0);
        for (int i = 0; i < head.length; i++) {
            cell(h, i, head[i], st.header);
            sh.setColumnWidth(i, widths[i] * 256);
        }
        h.setHeightInPoints(32);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(zone);
        int r = 1;
        for (MaintenanceRequest m : list) {
            Row row = sh.createRow(r++);
            cell(row, 0, Mapper.number(m), st.cell);
            cell(row, 1, m.getTitle(), st.wrap);
            cell(row, 2, m.getCategory().getLabel(), st.cell);
            cell(row, 3, m.getDorm(), st.center);
            cell(row, 4, m.getRoom(), st.center);
            cell(row, 5, cap(m.getPriority().name()), st.cell);
            cell(row, 6, m.getStatus().getLabel(), st.statusStyle(m.getStatus()));
            cell(row, 7, m.getReporter().getFullName(), st.cell);
            cell(row, 8, m.getWorker() == null ? "Not assigned" : m.getWorker().getFullName(), st.cell);
            cell(row, 9, fmt.format(m.getCreatedAt()), st.cell);
            cell(row, 10, m.hasVisit() ? m.getVisitDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) + String.format(" %02d:00", m.getVisitHour()) : "Not set", st.cell);
            if (m.getStatus().isResolved()) {
                Instant end = m.getCompletedAt() != null ? m.getCompletedAt() : m.getUpdatedAt();
                num(row, 11, round1(Duration.between(m.getCreatedAt(), end).toMinutes() / 60.0), st.decimal);
            } else cell(row, 11, "–", st.center);
            if (m.getRating() != null) num(row, 12, m.getRating(), st.centerNum); else cell(row, 12, "–", st.center);
        }
        sh.createFreezePane(2, 1);
        if (!list.isEmpty()) sh.setAutoFilter(new CellRangeAddress(0, list.size(), 0, head.length - 1));
        if (list.isEmpty()) text(sh, 2, 0, "No requests were submitted in this period.", st.note);
    }

    private void workersSheet(XSSFWorkbook wb, Styles st, StatsDto s) {
        Sheet sh = wb.createSheet("Workers");
        String[] head = {"Worker", "Specialty", "Assigned", "Resolved", "Average repair time (hours)", "Average rating (1–5)"};
        int[] widths = {24, 24, 11, 11, 18, 16};
        Row h = sh.createRow(0);
        for (int i = 0; i < head.length; i++) {
            cell(h, i, head[i], st.header);
            sh.setColumnWidth(i, widths[i] * 256);
        }
        h.setHeightInPoints(32);
        int r = 1;
        for (WorkerStats w : s.workers()) {
            Row row = sh.createRow(r++);
            cell(row, 0, w.name(), st.cell);
            cell(row, 1, w.specialty(), st.cell);
            num(row, 2, w.assigned(), st.centerNum);
            num(row, 3, w.resolved(), st.centerNum);
            if (w.avgHours() == null) cell(row, 4, "–", st.center); else num(row, 4, round1(w.avgHours()), st.decimal);
            if (w.avgRating() == null) cell(row, 5, "–", st.center); else num(row, 5, round1(w.avgRating()), st.decimal);
        }
        sh.createFreezePane(0, 1);
    }

    // ---------- helpers ----------

    private static int kv(Sheet sh, Styles st, int r, String label, Number value, String note) {
        return kv(sh, st, r, label, value, note, st.number);
    }

    private static int kv(Sheet sh, Styles st, int r, String label, Number value, String note, CellStyle style) {
        Row row = sh.createRow(r);
        cell(row, 0, label, st.label);
        if (value == null) cell(row, 1, "–", st.number); else num(row, 1, value.doubleValue(), style);
        cell(row, 2, note, st.note);
        return r + 1;
    }

    private static int row2(Sheet sh, Styles st, int r, String a, long b) {
        Row row = sh.createRow(r);
        cell(row, 0, a, st.cell);
        num(row, 1, b, st.cell);
        return r + 1;
    }

    private static void header(Sheet sh, Styles st, int r, String... names) {
        Row row = sh.createRow(r);
        for (int i = 0; i < names.length; i++) cell(row, i, names[i], st.header);
    }

    private static void text(Sheet sh, int r, int c, String v, CellStyle style) {
        Row row = sh.getRow(r) != null ? sh.getRow(r) : sh.createRow(r);
        cell(row, c, v, style);
    }

    private static void cell(Row row, int c, String v, CellStyle style) {
        Cell cell = row.createCell(c);
        cell.setCellValue(v == null ? "" : v); // always a string cell, so text such as "=SUM(1)" is never a formula
        cell.setCellStyle(style);
    }

    private static void num(Row row, int c, double v, CellStyle style) {
        Cell cell = row.createCell(c);
        cell.setCellValue(v);
        cell.setCellStyle(style);
    }

    private static double round1(double v) { return Math.round(v * 10) / 10.0; }

    private static String cap(String s) { return s.charAt(0) + s.substring(1).toLowerCase(); }

    /** Cell styles of one workbook. */
    private static final class Styles {
        final CellStyle title, section, note, label, number, percent, decimal, header, cell, wrap, center, centerNum;
        private final XSSFWorkbook wb;
        private final Map<RequestStatus, CellStyle> status = new java.util.EnumMap<>(RequestStatus.class);

        Styles(XSSFWorkbook wb) {
            this.wb = wb;
            title = style(font(true, 16, IndexedColors.DARK_BLUE), null, false, HorizontalAlignment.LEFT, false);
            section = style(font(true, 12, IndexedColors.DARK_BLUE), null, false, HorizontalAlignment.LEFT, false);
            note = style(font(false, 10, IndexedColors.GREY_50_PERCENT), null, false, HorizontalAlignment.LEFT, false);
            label = style(font(true, 11, IndexedColors.BLACK1), null, true, HorizontalAlignment.LEFT, false);
            number = style(font(true, 14, IndexedColors.DARK_BLUE), null, true, HorizontalAlignment.CENTER, false);
            percent = style(font(true, 14, IndexedColors.DARK_BLUE), null, true, HorizontalAlignment.CENTER, false);
            percent.setDataFormat(wb.createDataFormat().getFormat("0%"));
            decimal = style(font(false, 11, IndexedColors.BLACK1), null, true, HorizontalAlignment.CENTER, false);
            decimal.setDataFormat(wb.createDataFormat().getFormat("0.0"));
            header = style(font(true, 11, IndexedColors.WHITE), IndexedColors.DARK_BLUE, true, HorizontalAlignment.CENTER, true);
            cell = style(font(false, 11, IndexedColors.BLACK1), null, true, HorizontalAlignment.LEFT, false);
            wrap = style(font(false, 11, IndexedColors.BLACK1), null, true, HorizontalAlignment.LEFT, true);
            center = style(font(false, 11, IndexedColors.BLACK1), null, true, HorizontalAlignment.CENTER, false);
            centerNum = style(font(false, 11, IndexedColors.BLACK1), null, true, HorizontalAlignment.CENTER, false);
        }

        CellStyle statusStyle(RequestStatus s) {
            return status.computeIfAbsent(s, k -> style(font(true, 11, IndexedColors.BLACK1), switch (k) {
                case NEW -> IndexedColors.LIGHT_CORNFLOWER_BLUE;
                case ASSIGNED -> IndexedColors.LAVENDER;
                case IN_PROGRESS -> IndexedColors.LIGHT_YELLOW;
                case COMPLETED -> IndexedColors.LIGHT_GREEN;
                case CONFIRMED -> IndexedColors.LIGHT_TURQUOISE;
            }, true, HorizontalAlignment.CENTER, false));
        }

        private Font font(boolean bold, int size, IndexedColors color) {
            Font f = wb.createFont();
            f.setBold(bold);
            f.setFontHeightInPoints((short) size);
            f.setColor(color.getIndex());
            return f;
        }

        private CellStyle style(Font f, IndexedColors fill, boolean border, HorizontalAlignment h, boolean wrap) {
            CellStyle s = wb.createCellStyle();
            s.setFont(f);
            s.setAlignment(h);
            s.setVerticalAlignment(VerticalAlignment.CENTER);
            s.setWrapText(wrap);
            if (fill != null) {
                s.setFillForegroundColor(fill.getIndex());
                s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }
            if (border) {
                s.setBorderBottom(BorderStyle.THIN); s.setBorderTop(BorderStyle.THIN);
                s.setBorderLeft(BorderStyle.THIN); s.setBorderRight(BorderStyle.THIN);
                s.setBottomBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
                s.setTopBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
                s.setLeftBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
                s.setRightBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
            }
            return s;
        }
    }
}
