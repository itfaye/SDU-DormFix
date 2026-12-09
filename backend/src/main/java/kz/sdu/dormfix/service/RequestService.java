package kz.sdu.dormfix.service;

import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.domain.*;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.moderation.ModerationService;
import kz.sdu.dormfix.repository.DirectMessageRepository;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import kz.sdu.dormfix.repository.NotificationRepository;
import kz.sdu.dormfix.repository.RequestUpdateRepository;
import kz.sdu.dormfix.repository.WorkerRatingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.ArrayList;

/** Repair requests: creation with booking, the status workflow, assignment and comments. */
@Service
@Transactional
public class RequestService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH);

    private final MaintenanceRequestRepository requests;
    private final RequestUpdateRepository updates;
    private final NotificationRepository notificationRepo;
    private final DirectMessageRepository directMessages;
    private final UserService userService;
    private final NotificationService notifications;
    private final BookingRules rules;
    private final ModerationService moderation;
    private final FileStorageService files;
    private final WorkerRatingRepository ratings;
    private final ScheduleService schedule;

    public RequestService(MaintenanceRequestRepository requests, RequestUpdateRepository updates,
                          NotificationRepository notificationRepo, DirectMessageRepository directMessages, UserService userService,
                          NotificationService notifications, BookingRules rules, ModerationService moderation,
                          FileStorageService files, WorkerRatingRepository ratings, ScheduleService schedule) {
        this.schedule = schedule;
        this.ratings = ratings;
        this.moderation = moderation;
        this.files = files;
        this.requests = requests;
        this.updates = updates;
        this.notificationRepo = notificationRepo;
        this.directMessages = directMessages;
        this.userService = userService;
        this.notifications = notifications;
        this.rules = rules;
    }

    // ---------- reading ----------

    /** Students see their own requests, workers see assigned ones, admins see everything. */
    @Transactional(readOnly = true)
    public List<RequestDto> list(AuthUser me) {
        List<MaintenanceRequest> list = switch (me.role()) {
            case STUDENT -> requests.findByReporter_IdOrderByCreatedAtDesc(me.id());
            case WORKER -> requests.findByWorker_IdOrderByCreatedAtDesc(me.id());
            case ADMIN -> requests.findAllByOrderByCreatedAtDesc();
        };
        return Mapper.requests(list);
    }

    @Transactional(readOnly = true)
    public RequestDto get(AuthUser me, Long id) {
        return Mapper.request(loadVisible(me, id));
    }

    @Transactional(readOnly = true)
    public List<UpdateDto> updates(AuthUser me, Long id) {
        loadVisible(me, id);
        return updates.findByRequest_IdOrderByCreatedAtAsc(id).stream().map(Mapper::update).toList();
    }

    // ---------- creating ----------

    public RequestDto create(AuthUser me, CreateRequest dto) {
        if (!me.isStudent()) throw ApiException.forbidden("Only students can create requests");
        User reporter = userService.get(me.id());

        MaintenanceRequest r = new MaintenanceRequest();
        r.setTitle(dto.title().trim());
        r.setDescription(dto.description() == null ? null : dto.description().trim());
        r.setCategory(dto.category());
        r.setPriority(dto.priority());
        // The dormitory is always the student's own: to report in another one they must move first (room change request).
        // The room may differ (a shared room of their own dormitory).
        r.setDorm(Locations.dorm(reporter.getDorm()));
        r.setRoom(Locations.room(dto.room()));
        r.setReporter(reporter);

        r.setPhotoUrls(new ArrayList<>(FileStorageService.requireOwnUploads(dto.photoUrls())));

        User worker = null;
        if (dto.workerId() != null) {
            worker = userService.getWorker(dto.workerId());
            if (!worker.isActive() || !worker.isAvailable()) {
                throw ApiException.conflict(worker.getFullName() + " can't be booked right now. Let the dormitory office schedule the visit.")
                        .forField("workerId");
            }
            if (!worker.getCategories().contains(dto.category())) {
                throw ApiException.badRequest(worker.getFullName() + " doesn't handle " + dto.category().getLabel());
            }
            rules.validate(dto.visitDate(), dto.visitHour());
            if (requests.existsByWorker_IdAndVisitDateAndVisitHour(worker.getId(), dto.visitDate(), dto.visitHour())) {
                throw ApiException.conflict("This time slot was just booked. Please choose another one.");
            }
            if (schedule.isBlocked(worker.getId(), dto.visitDate(), dto.visitHour())) {
                throw ApiException.conflict(worker.getFullName() + " is not available at that time. Please choose another one.");
            }
            r.setWorker(worker);
            r.setVisitDate(dto.visitDate());
            r.setVisitHour(dto.visitHour());
            r.setVisitReminded(false);
            r.setStatus(RequestStatus.ASSIGNED);
        } else if (dto.visitDate() != null || dto.visitHour() != null) {
            throw ApiException.badRequest("Choose a worker to book a visit");
        }

        r = requests.saveAndFlush(r); // flush now so a double booking fails here with a clear error
        if (worker != null) {
            addStatusUpdate(r, reporter,
                    "Request created and visit booked with " + worker.getFullName() + " for " + visit(r) + ".", RequestStatus.ASSIGNED);
            notifications.notify(worker, "New visit booked",
                    visit(r) + " · Dorm " + r.getDorm() + ", room " + r.getRoom() + " · " + r.getTitle(), r.getId());
        } else {
            addStatusUpdate(r, reporter, "Request created. Dormitory staff will assign a worker.", RequestStatus.NEW);
            notifications.notifyAdmins("New " + r.getPriority().name().toLowerCase() + " priority report",
                    r.getCategory().getLabel() + " · Dorm " + r.getDorm() + ", room " + r.getRoom() + " needs a worker.",
                    r.getId());
        }
        return Mapper.request(r);
    }

    // ---------- workflow ----------

    /**
     * Allowed transitions:
     * worker:  ASSIGNED -> IN_PROGRESS -> COMPLETED
     * student: COMPLETED -> IN_PROGRESS ("not fixed yet")
     * admin:   may override the status, but a request without a worker can't be Assigned, In Progress or Completed,
     *          a request with a worker can't go back to New, and Confirmed needs the student's rating
     */
    public RequestDto changeStatus(AuthUser me, Long id, RequestStatus to, String noteText, List<String> photoUrls) {
        MaintenanceRequest r = loadVisible(me, id);
        RequestStatus from = r.getStatus();
        if (from == to) return Mapper.request(r);

        boolean allowed = switch (me.role()) {
            case ADMIN -> true;
            case WORKER -> isWorkerOf(me, r) && ((from == RequestStatus.ASSIGNED && to == RequestStatus.IN_PROGRESS)
                    || (from == RequestStatus.IN_PROGRESS && to == RequestStatus.COMPLETED));
            case STUDENT -> isReporter(me, r) && from == RequestStatus.COMPLETED && to == RequestStatus.IN_PROGRESS;
        };
        if (!allowed) throw ApiException.forbidden("You can't move this request from " + from.getLabel() + " to " + to.getLabel());
        if (to == RequestStatus.CONFIRMED) throw ApiException.badRequest("A repair is confirmed with a rating: use Confirm repair");
        if (me.isAdmin()) {
            if (to != RequestStatus.NEW && r.getWorker() == null) {
                throw ApiException.badRequest("Assign a worker first, then change the status");
            }
            if (to == RequestStatus.NEW && r.getWorker() != null) {
                throw ApiException.badRequest("This request already has a worker. Choose Assigned instead of New");
            }
        }

        // What was done: required from a worker who finishes a task (US21), optional for anybody else.
        String note = noteText == null ? "" : noteText.trim();
        List<String> photos = FileStorageService.requireOwnUploads(photoUrls);
        if (me.isWorker() && to == RequestStatus.COMPLETED && note.isEmpty()) {
            throw ApiException.badRequest("Describe what was repaired before marking the task completed").forField("note");
        }

        User actor = userService.get(me.id());
        r.setStatus(to);
        if (to == RequestStatus.COMPLETED) r.setCompletedAt(Instant.now());
        if (!to.isResolved()) {
            // sent back to work: the old completion time and rating no longer describe it
            r.setCompletedAt(null);
            r.setRating(null);
            r.setRatingFeedback(null);
            ratings.deleteByRequestId(r.getId()); // the rating no longer counts
        }
        r.touch();

        String text = me.isStudent() ? "The student reported that the problem is not fixed yet."
                : "Status changed to " + to.getLabel() + ".";
        addStatusUpdate(r, actor, text, to);
        if (!note.isEmpty() || !photos.isEmpty()) {
            addUpdate(r, actor, UpdateType.COMMENT, note.isEmpty() ? "Photo attached." : note, photos, null);
        }

        switch (to) {
            case IN_PROGRESS -> {
                if (me.isStudent()) {
                    notifications.notify(r.getWorker(), "Request reopened", r.getTitle() + " · the student says it's not fixed yet.", r.getId());
                } else {
                    notifications.notify(r.getReporter(), "Repair started", workerName(r) + " is working on " + r.getTitle() + ".", r.getId());
                }
            }
            case COMPLETED -> notifications.notify(r.getReporter(), "Your repair is complete",
                    workerName(r) + " finished the work. Check it and confirm.", r.getId());
            default -> { }
        }
        return Mapper.request(r);
    }

    /** The student confirms the repair and rates the service. */
    public RequestDto confirm(AuthUser me, Long id, int rating, String feedbackText) {
        MaintenanceRequest r = loadVisible(me, id);
        if (!isReporter(me, r) && !me.isAdmin()) throw ApiException.forbidden("Only the student who reported this can confirm it");
        if (r.getStatus() != RequestStatus.COMPLETED) throw ApiException.badRequest("Only completed repairs can be confirmed");
        r.setStatus(RequestStatus.CONFIRMED);
        r.setRating(rating);
        String feedback = feedbackText == null ? "" : feedbackText.trim();
        r.setRatingFeedback(feedback.isEmpty() ? null : feedback);
        r.touch();
        // The rating goes to whoever is assigned now, i.e. the worker who really did the job after any replacement.
        if (r.getWorker() != null && !ratings.existsByRequestId(r.getId())) {
            ratings.save(new WorkerRating(r.getWorker(), r.getId(), Mapper.number(r), rating, Instant.now()));
        }
        addStatusUpdate(r, userService.get(me.id()), "Repair confirmed. Rating: " + "★".repeat(rating) + "."
                + (feedback.isEmpty() ? "" : " \"" + feedback + "\""), RequestStatus.CONFIRMED);
        notifications.notify(r.getWorker(), "Student confirmed the repair",
                r.getTitle() + " · rated " + "★".repeat(rating), r.getId());
        return Mapper.request(r);
    }

    /** Admin assigns a worker and optionally books (or moves) the visit. */
    public RequestDto assign(AuthUser me, Long id, Assignment dto) {
        MaintenanceRequest r = load(id);
        User worker = userService.getWorker(dto.workerId());
        if (r.getStatus() == RequestStatus.COMPLETED || r.getStatus() == RequestStatus.CONFIRMED) {
            throw ApiException.badRequest("This repair is already finished, so it can't be given to a worker again");
        }
        if (!worker.isActive()) {
            throw ApiException.badRequest(worker.getFullName() + "'s account is deactivated").forField("workerId");
        }
        // "Other" has no specialist, so anybody may take it; every other category needs a matching worker.
        if (r.getCategory() != Category.OTHER && !worker.getCategories().contains(r.getCategory())) {
            throw ApiException.badRequest(worker.getFullName() + " doesn't handle " + r.getCategory().getLabel()).forField("workerId");
        }
        boolean hasVisit = dto.visitDate() != null || dto.visitHour() != null;
        if (hasVisit) {
            rules.validate(dto.visitDate(), dto.visitHour());
            if (requests.existsByWorker_IdAndVisitDateAndVisitHourAndIdNot(worker.getId(), dto.visitDate(), dto.visitHour(), r.getId())) {
                throw ApiException.conflict(worker.getFullName() + " is already booked at that time");
            }
            if (schedule.isBlocked(worker.getId(), dto.visitDate(), dto.visitHour())) {
                throw ApiException.conflict(worker.getFullName() + " is off at that time");
            }
        }
        User previous = r.getWorker();
        String oldVisit = r.hasVisit() ? visit(r) : null;
        r.setWorker(worker);
        if (hasVisit) {
            r.setVisitDate(dto.visitDate());
            r.setVisitHour(dto.visitHour());
            r.setVisitReminded(false);
        } else {
            r.clearVisit();
        }
        if (dto.priority() != null) r.setPriority(dto.priority());
        boolean replaced = previous != null && !previous.getId().equals(worker.getId());
        // A replacement has not started yet, even when the first worker already had.
        boolean becameAssigned = r.getStatus() == RequestStatus.NEW || (replaced && r.getStatus() == RequestStatus.IN_PROGRESS);
        if (becameAssigned) r.setStatus(RequestStatus.ASSIGNED);
        r.touch();
        requests.saveAndFlush(r);

        String when = r.hasVisit() ? " for " + visit(r) : "";
        addUpdate(r, userService.get(me.id()), UpdateType.STATUS,
                (replaced ? "Worker changed: " + previous.getFullName() + " → " + worker.getFullName() + when
                        : "Assigned to " + worker.getFullName() + when) + ". Priority: " + r.getPriority().name().toLowerCase() + ".",
                null, becameAssigned ? RequestStatus.ASSIGNED : null);
        boolean rescheduled = !replaced && previous != null && oldVisit != null && r.hasVisit() && !oldVisit.equals(visit(r));
        notifications.notify(worker, rescheduled ? "Visit rescheduled" : "New task assigned", r.getTitle() + when + " · Dorm " + r.getDorm() + ", room " + r.getRoom(), r.getId());
        notifications.notify(r.getReporter(), r.hasVisit() ? "Visit booked" : "Specialist assigned",
                worker.getFullName() + (r.hasVisit() ? " will come on " + visit(r) + "." : " will contact you about a time."), r.getId());
        if (replaced) {
            notifications.notify(previous, "Task reassigned", r.getTitle() + " was given to another worker.", r.getId());
        }
        return Mapper.request(r);
    }

    /** Students can cancel while nobody has started; admins can delete any request. */
    public void delete(AuthUser me, Long id) {
        MaintenanceRequest r = loadVisible(me, id);
        if (me.isWorker()) throw ApiException.forbidden("Workers can't delete requests");
        if (me.isStudent() && r.getStatus() != RequestStatus.NEW && r.getStatus() != RequestStatus.ASSIGNED) {
            throw ApiException.badRequest("This request is already being worked on and can't be cancelled");
        }
        if (r.getWorker() != null && r.getStatus().isActive()) {
            notifications.notify(r.getWorker(), "Visit cancelled", r.getTitle() + " · Dorm " + r.getDorm() + ", room " + r.getRoom(), null);
        }
        remove(r);
    }

    /**
     * Deletes finished requests for good, so they are not stored any more (administrators only).
     * <ul>
     *   <li>With {@code ids}: exactly those requests, which must all be finished (Completed or Confirmed);</li>
     *   <li>otherwise: every Confirmed request (and Completed ones too with {@code includeCompleted}) that was
     *       finished more than {@code olderThanDays} days ago.</li>
     * </ul>
     * With {@code dryRun} nothing is deleted and only the number is returned.
     */
    public PurgeResult purge(AuthUser me, Purge dto) {
        if (!me.isAdmin()) throw ApiException.forbidden("Only administrators can delete finished requests");
        List<MaintenanceRequest> victims;
        if (dto.ids() != null && !dto.ids().isEmpty()) {
            victims = new ArrayList<>();
            for (Long id : new java.util.LinkedHashSet<>(dto.ids())) {
                MaintenanceRequest r = load(id);
                if (!r.getStatus().isResolved()) {
                    throw ApiException.badRequest(Mapper.number(r) + " is still " + r.getStatus().getLabel()
                            + ". Only finished requests can be deleted this way.");
                }
                victims.add(r);
            }
        } else {
            int days = dto.olderThanDays() == null ? 0 : Math.max(0, dto.olderThanDays());
            Instant before = Instant.now().minus(java.time.Duration.ofDays(days));
            victims = requests.findAll().stream()
                    .filter(r -> r.getStatus() == RequestStatus.CONFIRMED
                            || (dto.includeCompleted() && r.getStatus() == RequestStatus.COMPLETED))
                    .filter(r -> (r.getCompletedAt() != null ? r.getCompletedAt() : r.getUpdatedAt()).isBefore(before))
                    .toList();
        }
        if (!dto.dryRun()) {
            // the bulk queries inside remove() clear the persistence context, so reload each request before removing it
            victims.stream().map(MaintenanceRequest::getId).toList().forEach(id -> remove(load(id)));
        }
        return new PurgeResult(victims.size(), !dto.dryRun());
    }

    /** Removes a request with everything that hangs on it: comments, notifications, links and uploaded photos. */
    private void remove(MaintenanceRequest r) {
        List<String> photos = new ArrayList<>(r.getPhotoUrls());
        r.getUpdates().forEach(u -> photos.addAll(u.getPhotoUrls()));
        if (r.getIncident() != null) r.getIncident().getRequests().remove(r);
        notificationRepo.deleteByRequestId(r.getId());
        directMessages.detachRequest(r.getId());
        requests.delete(r);
        requests.flush(); // the next bulk query clears the context and would drop a pending delete
        // Files are removed only once the database change has really been committed.
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override public void afterCommit() { files.delete(photos); }
                });
    }

    /** Administrators remove a comment (not a status step of the timeline); its photos are removed with it. */
    public void deleteComment(AuthUser me, Long requestId, Long updateId) {
        if (!me.isAdmin()) throw ApiException.forbidden("Only administrators can delete comments");
        MaintenanceRequest r = load(requestId);
        RequestUpdate u = r.getUpdates().stream().filter(x -> x.getId().equals(updateId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Comment"));
        if (u.getType() != UpdateType.COMMENT) throw ApiException.badRequest("Only comments can be deleted, not status changes");
        List<String> photos = new ArrayList<>(u.getPhotoUrls());
        r.getUpdates().remove(u);
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override public void afterCommit() { files.delete(photos); }
                });
    }

    public UpdateDto comment(AuthUser me, Long id, String text, List<String> photoUrls) {
    MaintenanceRequest r = loadVisible(me, id);
    User author = userService.get(me.id());
    moderation.check(me.id(), ModerationService.Channel.COMMENT, text.trim());
    RequestUpdate u = addUpdate(r, author, UpdateType.COMMENT, text.trim(), FileStorageService.requireOwnUploads(photoUrls));
    String title = "New comment from " + author.getFullName();
    if (!isReporter(me, r)) notifications.notify(r.getReporter(), title, r.getTitle(), r.getId());
    if (r.getWorker() != null && !isWorkerOf(me, r)) notifications.notify(r.getWorker(), title, r.getTitle(), r.getId());
    return Mapper.update(u);
    }

    /**
     * "I can't come at this time" (the worker of an Assigned visit only): the reason goes into the request's comments,
     * and the student and the administrators are told so the visit can be moved. The assignment itself does not change.
     */
    public UpdateDto declineVisit(AuthUser me, Long id, String reason) {
        MaintenanceRequest r = loadVisible(me, id);
        if (!me.isWorker() || !isWorkerOf(me, r)) throw ApiException.forbidden("Only the assigned worker can do this");
        if (r.getStatus() != RequestStatus.ASSIGNED) throw ApiException.badRequest("Only a visit that has not started can be declined");
        if (reason == null || reason.isBlank()) throw ApiException.badRequest("Say why you can't come");
        User worker = userService.get(me.id());
        String text = "Can't come" + (r.hasVisit() ? " on " + visit(r) : "") + ": " + reason.trim();
        RequestUpdate u = addUpdate(r, worker, UpdateType.COMMENT, text, null);
        notifications.notify(r.getReporter(), "The visit may be moved", worker.getFullName() + " can't come at the booked time. The office will agree a new one.", r.getId());
        notifications.notifyAdmins("Worker can't come", worker.getFullName() + " · " + r.getTitle() + " · " + reason.trim(), r.getId());
        return Mapper.update(u);
    }

    // ---------- helpers ----------

    MaintenanceRequest load(Long id) {
        return requests.findById(id).orElseThrow(() -> ApiException.notFound("Request"));
    }

    private MaintenanceRequest loadVisible(AuthUser me, Long id) {
        MaintenanceRequest r = load(id);
        boolean visible = me.isAdmin() || isReporter(me, r) || isWorkerOf(me, r);
        if (!visible) throw ApiException.notFound("Request");
        return r;
    }

    RequestUpdate addUpdate(MaintenanceRequest r, User author, UpdateType type, String text) {
        return addUpdate(r, author, type, text, null);
    }

    /** A status change; {@code toStatus} makes it a dated step of the progress timeline. */
    RequestUpdate addStatusUpdate(MaintenanceRequest r, User author, String text, RequestStatus toStatus) {
        return addUpdate(r, author, UpdateType.STATUS, text, null, toStatus);
    }

    RequestUpdate addUpdate(MaintenanceRequest r, User author, UpdateType type, String text, List<String> photoUrls) {
        return addUpdate(r, author, type, text, photoUrls, null);
    }

    RequestUpdate addUpdate(MaintenanceRequest r, User author, UpdateType type, String text, List<String> photoUrls,
                            RequestStatus toStatus) {
        RequestUpdate u = new RequestUpdate();
        u.setRequest(r);
        u.setAuthor(author);
        u.setType(type);
        u.setText(text);
        u.setToStatus(toStatus);
        if (photoUrls != null) u.setPhotoUrls(new ArrayList<>(photoUrls));
        r.getUpdates().add(u);
        return updates.save(u);
    }

    private static boolean isReporter(AuthUser me, MaintenanceRequest r) {
        return r.getReporter().getId().equals(me.id());
    }

    private static boolean isWorkerOf(AuthUser me, MaintenanceRequest r) {
        return r.getWorker() != null && r.getWorker().getId().equals(me.id());
    }

    private static String workerName(MaintenanceRequest r) {
        return r.getWorker() != null ? r.getWorker().getFullName() : "The worker";
    }

    static String visit(MaintenanceRequest r) {
        return r.getVisitDate().format(DAY) + ", " + String.format("%02d:00", r.getVisitHour());
    }
}
