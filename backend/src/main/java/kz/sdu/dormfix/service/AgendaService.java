package kz.sdu.dormfix.service;

import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.domain.*;
import kz.sdu.dormfix.dto.Dtos.AgendaItem;
import kz.sdu.dormfix.dto.Dtos.WorkerAgenda;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** A worker's own agenda: visits in chronological order with everything needed to get there and do the job. */
@Service
@Transactional(readOnly = true)
public class AgendaService {

    static final int MAX_DAYS = 62;
    private static final List<RequestStatus> OPEN = List.of(RequestStatus.NEW, RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS);

    private final MaintenanceRequestRepository requests;
    private final BookingRules rules;

    public AgendaService(MaintenanceRequestRepository requests, BookingRules rules) {
        this.requests = requests;
        this.rules = rules;
    }

    public WorkerAgenda agenda(AuthUser me, LocalDate from, LocalDate to) {
        if (!me.isWorker()) throw ApiException.forbidden("Only workers have an agenda");
        if (to.isBefore(from)) throw ApiException.badRequest("The end of the period is before its start");
        if (ChronoUnit.DAYS.between(from, to) > MAX_DAYS) throw ApiException.badRequest("Choose a period of at most " + MAX_DAYS + " days");
        List<AgendaItem> items = requests
                .findByWorker_IdAndVisitDateBetweenOrderByVisitDateAscVisitHourAsc(me.id(), from, to).stream()
                .map(AgendaService::item).toList();
        List<AgendaItem> waiting = requests.findByWorker_IdAndVisitDateIsNullAndStatusIn(me.id(), OPEN).stream()
                .map(AgendaService::item).toList();
        return new WorkerAgenda(from, to, items, waiting);
    }

    /** The worker's visits as an iCalendar file (one event per visit, a reminder 30 minutes before, times in UTC). */
    public String calendar(AuthUser me, LocalDate from, LocalDate to) {
        WorkerAgenda a = agenda(me, from, to);
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
        java.time.ZoneId zone = rules.zone();
        String stamp = f.format(java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC));
        StringBuilder sb = new StringBuilder();
        line(sb, "BEGIN:VCALENDAR");
        line(sb, "VERSION:2.0");
        line(sb, "PRODID:-//SDU DormFix//Worker schedule//EN");
        line(sb, "CALSCALE:GREGORIAN");
        line(sb, "X-WR-CALNAME:SDU DormFix visits");
        for (AgendaItem i : a.items()) {
            java.time.ZonedDateTime start = i.date().atTime(i.hour(), 0).atZone(zone).withZoneSameInstant(java.time.ZoneOffset.UTC);
            String details = i.categoryLabel() + " · " + i.status().getLabel()
                    + (i.description() == null ? "" : "\n" + i.description())
                    + "\nReported by " + i.reporterName() + (i.reporterPhone() == null ? "" : " " + i.reporterPhone());
            line(sb, "BEGIN:VEVENT");
            line(sb, "UID:visit-" + i.id() + "@dormfix.sdu");
            line(sb, "DTSTAMP:" + stamp);
            line(sb, "DTSTART:" + f.format(start));
            line(sb, "DTEND:" + f.format(start.plusHours(1)));
            line(sb, "SUMMARY:" + esc(i.address() + " · " + i.title()));
            line(sb, "LOCATION:" + esc(i.address()));
            line(sb, "DESCRIPTION:" + esc(details));
            line(sb, "BEGIN:VALARM");
            line(sb, "TRIGGER:-PT30M");
            line(sb, "ACTION:DISPLAY");
            line(sb, "DESCRIPTION:Visit in 30 minutes");
            line(sb, "END:VALARM");
            line(sb, "END:VEVENT");
        }
        line(sb, "END:VCALENDAR");
        return sb.toString();
    }

    private static void line(StringBuilder sb, String s) {
        sb.append(s).append("\r\n");
    }

    /** iCalendar text escaping: backslash, semicolon, comma and line breaks. */
    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r", "").replace("\n", "\\n");
    }

    static AgendaItem item(MaintenanceRequest r) {
        Integer floor = null;
        String type = null;
        try {
            floor = Locations.floor(r.getRoom());
            type = Locations.type(r.getRoom()).getLabel();
        } catch (RuntimeException ignored) {
            // an unusual room: show it as typed
        }
        String address = "Dorm " + r.getDorm() + (floor != null ? " · Floor " + floor : "") + " · Room " + r.getRoom()
                + (type != null ? " (" + type + ")" : "");
        List<String> comments = r.getUpdates().stream()
                .filter(u -> u.getType() == UpdateType.COMMENT)
                .map(u -> u.getAuthor().getFullName() + ": " + u.getText())
                .toList();
        Integer hour = r.getVisitHour();
        User reporter = r.getReporter();
        return new AgendaItem(r.getId(), Mapper.request(r).number(), r.getTitle(), r.getDescription(), r.getCategory(),
                r.getCategory().getLabel(), r.getPriority(), r.getStatus(), r.getVisitDate(), hour, hour == null ? null : hour + 1,
                r.getDorm(), r.getRoom(), floor, type, address, reporter.getFullName(), reporter.getPhone(),
                r.getIncident() == null ? null : r.getIncident().getCode(), comments);
    }
}
