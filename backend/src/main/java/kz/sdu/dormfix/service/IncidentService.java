package kz.sdu.dormfix.service;

import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.domain.*;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.IncidentRepository;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Incidents group several reports that share one cause (e.g. a Wi-Fi outage on a floor).
 * Resolving an incident completes every linked report; each student then confirms their own.
 */
@Service
@Transactional
public class IncidentService {

    private final IncidentRepository incidents;
    private final MaintenanceRequestRepository requests;
    private final RequestService requestService;
    private final UserService userService;
    private final NotificationService notifications;

    public IncidentService(IncidentRepository incidents, MaintenanceRequestRepository requests,
                           RequestService requestService, UserService userService,
                           NotificationService notifications) {
        this.incidents = incidents;
        this.requests = requests;
        this.requestService = requestService;
        this.userService = userService;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<IncidentDto> list() {
        return incidents.findAllByOrderByCreatedAtDesc().stream().map(Mapper::incident).toList();
    }

    public IncidentDto create(AuthUser me, CreateIncident dto) {
        User admin = userService.get(me.id());
        User worker = activeWorker(dto.workerId());
        // check every report before anything is saved, so a bad one leaves nothing behind
        for (Long rid : dto.requestIds()) requireOpenReport(requestService.load(rid));

        Incident inc = new Incident();
        inc.setCode(String.format("INC-%02d", incidents.count() + 1));
        inc.setTitle(dto.title().trim());
        inc.setLocation(dto.location().trim());
        inc.setDescription(dto.description());
        inc.setPriority(dto.priority());
        inc.setWorker(worker);
        inc = incidents.save(inc);

        for (Long rid : dto.requestIds()) {
            MaintenanceRequest r = requestService.load(rid);
            attach(inc, r, admin);
        }
        return Mapper.incident(inc);
    }

    public IncidentDto changeStatus(AuthUser me, Long id, IncidentStatus status) {
        Incident inc = load(id);
        if (inc.getWorker() == null && status != IncidentStatus.OPEN) {
            throw ApiException.badRequest(inc.getCode() + " has no worker yet. Assign one first.");
        }
        User admin = userService.get(me.id());
        inc.setStatus(status);
        inc.setUpdatedAt(Instant.now());
        Instant now = Instant.now();

        for (MaintenanceRequest r : inc.getRequests()) {
            if (status == IncidentStatus.IN_PROGRESS && (r.getStatus() == RequestStatus.NEW || r.getStatus() == RequestStatus.ASSIGNED)) {
                r.setStatus(RequestStatus.IN_PROGRESS);
                r.touch();
                requestService.addStatusUpdate(r, admin, "Work started on " + inc.getCode() + ".", RequestStatus.IN_PROGRESS);
                notifications.notify(r.getReporter(), "Repair started",
                        inc.getCode() + ": " + inc.getTitle() + " is being fixed.", r.getId());
            }
            if (status == IncidentStatus.RESOLVED && !r.getStatus().isResolved()) {
                r.setStatus(RequestStatus.COMPLETED);
                r.setCompletedAt(now);
                r.touch();
                requestService.addUpdate(r, admin, UpdateType.STATUS,
                        "Fixed as part of " + inc.getCode() + ". Please check and confirm.", null, RequestStatus.COMPLETED);
                notifications.notify(r.getReporter(), "Your repair is complete",
                        inc.getCode() + " was resolved. Check your room and confirm.", r.getId());
            }
        }
        if (status == IncidentStatus.RESOLVED) inc.setResolvedAt(now);

        // Students who only said "same problem" have no request of their own to update, so tell them directly.
        Set<Long> withRequest = new HashSet<>();
        inc.getRequests().forEach(r -> withRequest.add(r.getReporter().getId()));
        for (IncidentReport report : inc.getSameProblemReports()) {
            User follower = report.getStudent();
            if (withRequest.contains(follower.getId())) continue;
            if (status == IncidentStatus.IN_PROGRESS) {
                notifications.notify(follower, "Repair started", inc.getCode() + ": " + inc.getTitle() + " is being fixed.", null);
            } else if (status == IncidentStatus.RESOLVED) {
                notifications.notify(follower, "Problem resolved",
                        inc.getCode() + ": " + inc.getTitle() + " was resolved. Thank you for your patience.", null);
            }
        }
        return Mapper.incident(inc);
    }

    public IncidentDto changeWorker(AuthUser me, Long id, Long workerId) {
        Incident inc = load(id);
        if (inc.getStatus() == IncidentStatus.RESOLVED) throw ApiException.badRequest(inc.getCode() + " is already resolved");
        User worker = activeWorker(workerId);
        inc.setWorker(worker);
        inc.setUpdatedAt(Instant.now());
        for (MaintenanceRequest r : inc.getRequests()) {
            moveToWorker(r, worker);
        }
        notifications.notify(worker, "Incident assigned", inc.getCode() + ": " + inc.getTitle() + " · " + inc.getLocation(), null);
        return Mapper.incident(inc);
    }

    public IncidentDto link(AuthUser me, Long id, Long requestId) {
        Incident inc = load(id);
        if (inc.getStatus() == IncidentStatus.RESOLVED) throw ApiException.badRequest(inc.getCode() + " is already resolved");
        MaintenanceRequest r = requestService.load(requestId);
        requireOpenReport(r);
        if (r.getIncident() != null && !r.getIncident().getId().equals(id)) {
            throw ApiException.badRequest("This report already belongs to " + r.getIncident().getCode());
        }
        attach(inc, r, userService.get(me.id()));
        inc.setUpdatedAt(Instant.now());
        return Mapper.incident(inc);
    }

    public IncidentDto unlink(AuthUser me, Long id, Long requestId) {
        Incident inc = load(id);
        MaintenanceRequest r = requestService.load(requestId);
        if (r.getIncident() == null || !r.getIncident().getId().equals(id)) {
            throw ApiException.badRequest("This report isn't linked to " + inc.getCode());
        }
        r.setIncident(null);
        r.touch();
        inc.getRequests().remove(r);
        inc.setUpdatedAt(Instant.now());
        requestService.addUpdate(r, userService.get(me.id()), UpdateType.STATUS, "Unlinked from " + inc.getCode() + ".");
        return Mapper.incident(inc);
    }

    private void attach(Incident inc, MaintenanceRequest r, User admin) {
        if (r.getIncident() != null && r.getIncident().getId().equals(inc.getId())) return;
        if (r.getIncident() != null) {
            throw ApiException.badRequest(Mapper.number(r) + " already belongs to " + r.getIncident().getCode());
        }
        r.setIncident(inc);
        moveToWorker(r, inc.getWorker());
        boolean becameAssigned = r.getStatus() == RequestStatus.NEW;
        if (becameAssigned) r.setStatus(RequestStatus.ASSIGNED);
        r.touch();
        inc.getRequests().add(r);
        requestService.addUpdate(r, admin, UpdateType.STATUS,
                "Linked to " + inc.getCode() + " (" + inc.getTitle() + "). "
                        + inc.getWorker().getFullName() + " is handling the shared cause.", null, becameAssigned ? RequestStatus.ASSIGNED : null);
        notifications.notify(r.getReporter(), "Your report was grouped",
                "Several students reported the same problem. " + inc.getCode() + ": " + inc.getTitle() + ".", r.getId());
    }

    /** A booked hour belongs to a specific worker, so it is released when the worker changes. */
    private void moveToWorker(MaintenanceRequest r, User worker) {
        if (r.getWorker() != null && !r.getWorker().getId().equals(worker.getId())) {
            r.clearVisit();
        }
        r.setWorker(worker);
        r.touch();
    }

    private User activeWorker(Long workerId) {
        User worker = userService.getWorker(workerId);
        if (!worker.isActive()) throw ApiException.badRequest(worker.getFullName() + "'s account is deactivated").forField("workerId");
        return worker;
    }

    /** Only reports that are still being handled can join an incident; a finished repair stays as it is. */
    private static void requireOpenReport(MaintenanceRequest r) {
        if (r.getStatus().isResolved()) {
            throw ApiException.badRequest(Mapper.number(r) + " is already finished, so it can't be grouped");
        }
    }

    private Incident load(Long id) {
        return incidents.findById(id).orElseThrow(() -> ApiException.notFound("Incident"));
    }

    /** Active reports that are not linked to any incident yet. */
    @Transactional(readOnly = true)
    public List<RequestDto> linkCandidates() {
        List<RequestStatus> active = new ArrayList<>(List.of(RequestStatus.NEW, RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS));
        return Mapper.requests(requests.findByIncidentIsNullAndStatusIn(active));
    }
}
