package kz.sdu.dormfix.service;

import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.domain.Incident;
import kz.sdu.dormfix.domain.IncidentReport;
import kz.sdu.dormfix.domain.IncidentStatus;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.KnownProblemDto;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.IncidentReportRepository;
import kz.sdu.dormfix.domain.Category;
import kz.sdu.dormfix.domain.MaintenanceRequest;
import kz.sdu.dormfix.domain.RequestStatus;
import kz.sdu.dormfix.repository.IncidentRepository;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * "I have the same problem" (US26). A student sees the unresolved incidents of their own dormitory and can
 * link themselves to one instead of sending a duplicate request. The link is one row per student and incident,
 * so asking twice changes nothing. Students never see who else is affected, only how many.
 */
@Service
@Transactional
public class KnownProblemService {

    private final IncidentRepository incidents;
    private final IncidentReportRepository reports;
    private final UserService userService;
    private final MaintenanceRequestRepository requests;
    private final IncidentAutoService auto;
    private final NotificationService notifications;

    public KnownProblemService(IncidentRepository incidents, IncidentReportRepository reports, UserService userService,
                               MaintenanceRequestRepository requests, IncidentAutoService auto, NotificationService notifications) {
        this.requests = requests;
        this.auto = auto;
        this.notifications = notifications;
        this.incidents = incidents;
        this.reports = reports;
        this.userService = userService;
    }

    private User student(AuthUser me) {
        if (!me.isStudent()) throw ApiException.forbidden("Only students can report the same problem");
        return userService.get(me.id());
    }

    /** Unresolved incidents in the student's dormitory. */
    @Transactional(readOnly = true)
    public List<KnownProblemDto> list(AuthUser me) {
        User s = student(me);
        return incidents.findByStatusNotOrderByCreatedAtDesc(IncidentStatus.RESOLVED).stream()
                .filter(i -> relevant(i, s))
                .map(i -> dto(i, s))
                .toList();
    }

    /**
     * What the student may be about to report again: unresolved incidents of their dormitory about this category and
     * single reports of neighbours (the text never names the neighbour or repeats their title).
     */
    @Transactional(readOnly = true)
    public List<KnownProblemDto> similar(AuthUser me, Category category) {
        User s = student(me);
        if (category == null || !IncidentAutoService.COMMON.contains(category)) return List.of();
        List<KnownProblemDto> out = new java.util.ArrayList<>();
        incidents.findByStatusNotOrderByCreatedAtDesc(IncidentStatus.RESOLVED).stream()
                .filter(i -> relevant(i, s))
                .filter(i -> i.getRequests().stream().anyMatch(r -> r.getCategory() == category)
                        || i.getTitle().startsWith(category.getLabel() + " problem"))
                .forEach(i -> out.add(dto(i, s)));
        List<RequestStatus> open = List.of(RequestStatus.NEW, RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS);
        requests.findByIncidentIsNullAndStatusIn(open).stream()
                .filter(r -> r.getCategory() == category && r.getDorm().equalsIgnoreCase(s.getDorm() == null ? "" : s.getDorm().trim()))
                .filter(r -> !r.getReporter().getId().equals(s.getId()))
                .limit(3)
                .forEach(r -> out.add(new KnownProblemDto(r.getId(), "", category.getLabel() + " problem reported in Dorm " + r.getDorm(),
                        "Dorm " + r.getDorm(), "A neighbour reported this " + ago(r) + ". If it is your problem too, tell us here instead of sending a new request.",
                        r.getStatus() == RequestStatus.IN_PROGRESS ? IncidentStatus.IN_PROGRESS : IncidentStatus.OPEN, 1, false, "REQUEST")));
        return out;
    }

    private static String ago(MaintenanceRequest r) {
        long h = java.time.Duration.between(r.getCreatedAt(), java.time.Instant.now()).toHours();
        return h < 1 ? "less than an hour ago" : h < 24 ? h + " h ago" : (h / 24) + " day" + (h / 24 == 1 ? "" : "s") + " ago";
    }

    /**
     * "I have this problem too" on a neighbour's single report: the report becomes an incident (with the student linked
     * to it) and nothing new is created for the student. Safe to repeat.
     */
    public KnownProblemDto reportSameRequest(AuthUser me, Long requestId) {
        User s = student(me);
        MaintenanceRequest r = requests.findById(requestId)
                .filter(x -> x.getStatus().isActive())
                .filter(x -> IncidentAutoService.COMMON.contains(x.getCategory()))
                .filter(x -> s.getDorm() != null && x.getDorm().equalsIgnoreCase(s.getDorm().trim()))
                .orElseThrow(() -> ApiException.notFound("Problem"));
        if (r.getReporter().getId().equals(s.getId())) throw ApiException.badRequest("This is your own report");
        Incident inc = r.getIncident();
        if (inc == null) {
            inc = auto.create(List.of(r));
        }
        return reportSame(me, inc.getId());
    }

    /** Links the student to the incident. Safe to repeat: the student stays linked once and no request is created. */
    public KnownProblemDto reportSame(AuthUser me, Long incidentId) {
        User s = student(me);
        // An unknown, resolved or foreign-dormitory incident all look the same from outside: not found.
        Incident inc = incidents.findById(incidentId)
                .filter(i -> i.getStatus() != IncidentStatus.RESOLVED)
                .filter(i -> relevant(i, s))
                .orElseThrow(() -> ApiException.notFound("Problem"));

        if (!involved(inc, s)) {
            IncidentReport r = new IncidentReport();
            r.setIncident(inc);
            r.setStudent(s);
            r = reports.saveAndFlush(r);
            inc.getSameProblemReports().add(r);
        }
        return dto(inc, s);
    }

    /** The student already has a request in this incident or has already said "same problem". */
    private boolean involved(Incident inc, User s) {
        return inc.getRequests().stream().anyMatch(r -> r.getReporter().getId().equals(s.getId()))
                || reports.existsByIncident_IdAndStudent_Id(inc.getId(), s.getId());
    }

    /** The incident concerns the student's dormitory (named in its location, or one of its requests is from there). */
    static boolean relevant(Incident inc, User s) {
        String dorm = s.getDorm() == null ? "" : s.getDorm().trim();
        if (dorm.isEmpty()) return false;
        Pattern named = Pattern.compile("\\bdorm\\s+" + Pattern.quote(dorm) + "\\b", Pattern.CASE_INSENSITIVE);
        return named.matcher(inc.getLocation()).find()
                || inc.getRequests().stream().anyMatch(r -> dorm.equalsIgnoreCase(r.getDorm()));
    }

    private KnownProblemDto dto(Incident inc, User s) {
        Set<Long> affected = new HashSet<>();
        inc.getRequests().forEach(r -> affected.add(r.getReporter().getId()));
        inc.getSameProblemReports().forEach(r -> affected.add(r.getStudent().getId()));
        return new KnownProblemDto(inc.getId(), inc.getCode(), inc.getTitle(), inc.getLocation(), inc.getDescription(),
                inc.getStatus(), affected.size(), involved(inc, s), "INCIDENT");
    }
}
