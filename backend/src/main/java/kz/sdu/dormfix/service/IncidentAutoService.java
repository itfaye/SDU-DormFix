package kz.sdu.dormfix.service;

import kz.sdu.dormfix.domain.*;
import kz.sdu.dormfix.repository.IncidentRepository;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Groups duplicate reports into incidents without waiting for an administrator.
 * <p>
 * Only common problems are grouped (Wi-Fi, heating, electricity, plumbing, cleaning): a broken desk is never the same
 * problem as a neighbour's. When a student reports such a problem in a dormitory:
 * <ol>
 *   <li>if an unresolved incident of the same kind already exists in that dormitory, the report joins it;</li>
 *   <li>otherwise, when {@value #THRESHOLD} different students have sent the same kind of report within the last
 *       two days, an incident is created for all of them. It has no worker yet, the administrators are told to assign one.</li>
 * </ol>
 */
@Service
@Transactional
public class IncidentAutoService {

    /** Categories that can be the same problem for several residents. */
    public static final Set<Category> COMMON = EnumSet.of(Category.WIFI, Category.HEATING, Category.ELECTRICITY,
            Category.PLUMBING, Category.CLEANING);
    public static final int THRESHOLD = 3;
    static final Duration WINDOW = Duration.ofDays(2);
    private static final List<RequestStatus> ACTIVE = List.of(RequestStatus.NEW, RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS);

    private final IncidentRepository incidents;
    private final MaintenanceRequestRepository requests;
    private final RequestService requestService;
    private final NotificationService notifications;

    public IncidentAutoService(IncidentRepository incidents, MaintenanceRequestRepository requests,
                               RequestService requestService, NotificationService notifications) {
        this.incidents = incidents;
        this.requests = requests;
        this.requestService = requestService;
        this.notifications = notifications;
    }

    /** The same kind of problem in the same dormitory (a different report). */
    static boolean sameKind(MaintenanceRequest a, MaintenanceRequest b) {
        return !a.getId().equals(b.getId()) && a.getCategory() == b.getCategory() && a.getDorm().equalsIgnoreCase(b.getDorm());
    }

    /** Called after a student's request has been saved. Does nothing when the report is not a common problem. */
    public void afterCreate(Long requestId) {
        MaintenanceRequest r = requests.findById(requestId).orElse(null);
        if (r == null || r.getIncident() != null || !COMMON.contains(r.getCategory())) return;

        for (Incident i : incidents.findByStatusNotOrderByCreatedAtDesc(IncidentStatus.RESOLVED)) {
            if (i.getRequests().stream().anyMatch(x -> sameKind(x, r))) {
                attach(i, r, "Your report was grouped with " + i.getCode() + " because the same problem was already reported.");
                return;
            }
        }
        Instant since = Instant.now().minus(WINDOW);
        List<MaintenanceRequest> group = requests.findByIncidentIsNullAndStatusIn(ACTIVE).stream()
                .filter(x -> x.getId().equals(r.getId()) || (sameKind(x, r) && x.getCreatedAt().isAfter(since)))
                .toList();
        if (group.stream().map(x -> x.getReporter().getId()).distinct().count() >= THRESHOLD) {
            create(group);
        }
    }

    /** Creates an incident for the given reports (all of one category and dormitory, none in an incident yet). */
    public Incident create(List<MaintenanceRequest> group) {
        MaintenanceRequest first = group.get(0);
        Incident inc = new Incident();
        inc.setCode(String.format("INC-%02d", incidents.count() + 1));
        inc.setTitle(first.getCategory().getLabel() + " problem · Dorm " + first.getDorm());
        inc.setLocation("Dorm " + first.getDorm());
        inc.setDescription("Grouped automatically: residents reported the same problem.");
        inc.setPriority(group.stream().map(MaintenanceRequest::getPriority).max(Comparator.naturalOrder()).orElse(Priority.MEDIUM));
        inc.setAuto(true);
        Set<Long> workers = new HashSet<>();
        group.forEach(x -> workers.add(x.getWorker() == null ? 0L : x.getWorker().getId()));
        if (workers.size() == 1 && first.getWorker() != null) inc.setWorker(first.getWorker());
        inc = incidents.save(inc);
        for (MaintenanceRequest x : group) {
            attach(inc, x, "Several residents reported the same problem. " + inc.getCode() + ": " + inc.getTitle() + ".");
        }
        notifications.notifyAdmins("Incident created automatically",
                inc.getCode() + " · " + inc.getTitle() + " · " + group.size() + " report" + (group.size() == 1 ? "" : "s")
                        + (inc.getWorker() == null ? ". Assign a worker." : "."), null);
        return inc;
    }

    private void attach(Incident inc, MaintenanceRequest r, String studentText) {
        r.setIncident(inc);
        r.touch();
        inc.getRequests().add(r);
        inc.setUpdatedAt(Instant.now());
        requestService.addUpdate(r, r.getReporter(), UpdateType.STATUS,
                "Linked to " + inc.getCode() + " (" + inc.getTitle() + ") automatically.");
        notifications.notify(r.getReporter(), "Your report was grouped", studentText, r.getId());
    }
}
