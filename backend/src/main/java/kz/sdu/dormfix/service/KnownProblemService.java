package kz.sdu.dormfix.service;

import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.domain.Incident;
import kz.sdu.dormfix.domain.IncidentReport;
import kz.sdu.dormfix.domain.IncidentStatus;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.KnownProblemDto;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.IncidentReportRepository;
import kz.sdu.dormfix.repository.IncidentRepository;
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

    public KnownProblemService(IncidentRepository incidents, IncidentReportRepository reports, UserService userService) {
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
                inc.getStatus(), affected.size(), involved(inc, s));
    }
}
