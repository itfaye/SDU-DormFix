package kz.sdu.dormfix.dto;

import jakarta.validation.constraints.*;
import kz.sdu.dormfix.domain.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** All request/response bodies of the REST API. */
public final class Dtos {

    private Dtos() {}

    // ---------- auth & users ----------

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password) {}

    public record RegisterRequest(
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Email @Pattern(regexp = "(?i).+@sdu\\.edu\\.kz$", message = "use your @sdu.edu.kz email") String email,
            @NotBlank @Size(min = 8, max = 100, message = "use at least 8 characters") String password,
            @NotBlank @Size(max = 10) String dorm,
            @NotBlank @Size(max = 20) String room,
            @Pattern(regexp = "^$|FEMALE|MALE", message = "choose female or male") String gender) {}

    public record ProfileUpdate(
            @NotBlank @Size(max = 100) String fullName,
            @Size(max = 10) String dorm,
            @Size(max = 20) String room,
            @Pattern(regexp = "^$|FEMALE|MALE", message = "choose female or male") String gender,
            @Size(max = 20) @Pattern(regexp = "^$|^[+0-9 ()-]{7,20}$", message = "enter a valid phone number, for example +7 701 555 0214") String phone) {}

    public record UserDto(Long id, String fullName, String email, Role role,
                          String dorm, String room, String specialty, Set<Category> categories, String phone,
                          String gender) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 100, message = "use at least 8 characters") String newPassword) {}

    public record AuthResponse(String token, UserDto user) {}

    /** "SUCCESS" (signed in, token and user set) or "VERIFICATION_REQUIRED" (a confirmation link was sent first). */
    public record RegisterResponse(String status, String token, UserDto user) {}

    public record VerifyEmailRequest(@NotBlank String token) {}

    public record ResendVerificationRequest(@NotBlank @Email String email) {}

    public record SduLoginRequest(@NotBlank String sduId, @NotBlank String password) {}

    public record SduVerifyRequest(@NotBlank String pendingId, @NotBlank String code) {}

    public record SduAuthResponse(@NotBlank String status, String token, String pendingId, UserDto user) {}

    public record CreateWorkerRequest(
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Email String email,
            @NotBlank @Size(max = 60) String specialty,
            @NotEmpty Set<Category> categories) {}

    public record NewWorkerDto(UserDto user, String tempPassword) {}

    /** Everything the administrator edits about a worker. */
    public record UpdateWorkerRequest(
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Size(max = 60) String specialty,
            @NotEmpty Set<Category> categories,
            @NotNull Boolean available,
            @NotNull Boolean active) {}

    public record WorkerAdminDto(Long id, String fullName, String email, String specialty, Set<Category> categories,
                                 boolean available, boolean active) {}

    public record ForgotPasswordRequest(@NotBlank @Email String email) {}

    public record ResetPasswordRequest(@NotBlank String token, @NotBlank @Size(min = 8, max = 100, message = "use at least 8 characters") String newPassword) {}

    public record WorkerDto(Long id, String fullName, String specialty, Set<Category> categories, boolean available) {}

    public record CategoryDto(Category id, String name, WorkerDto worker) {}

    public record SlotsDto(Long workerId, LocalDate date, List<Integer> hours, List<Integer> booked) {}

    public record DayLoad(LocalDate date, int booked, int capacity, int blocked) {}

    /** What one hour of a worker's day looks like: FREE, BOOKED (with its request), BLOCKED (time off) or PAST (free but gone). */
    public record SlotInfo(int hour, String state, boolean past, SlotRequest request) {}

    public record SlotRequest(Long id, String number, String title, String reporterName, String dorm, String room, RequestStatus status) {}

    public record DayPlan(LocalDate date, List<SlotInfo> slots, int booked, int blocked, int free) {}

    public record WorkerWeek(WorkerDto worker, List<DayPlan> days) {}

    public record VisitRef(Long requestId, String number, String title, LocalDate date, int hour) {}

    public record SlotRef(LocalDate date, int hour) {}

    /** One row of the team schedule: week load, whether the worker is busy now, the next visit and the next free hour. */
    public record WorkerOverview(WorkerDto worker, List<DayLoad> days, int weekBooked, int weekFree, int weekBlocked,
                                 boolean busyNow, boolean blockedNow, VisitRef next, Long minutesToNext, SlotRef nextFree) {}

    /** Block ({@code blocked=true}) or release some hours of one day for a worker. */
    public record BlockInput(LocalDate date, List<Integer> hours, boolean blocked) {}

    public record BlockResult(int changed, List<Integer> skipped) {}

    public record WorkerSchedule(WorkerDto worker, List<DayLoad> days) {}

    public record StudentDto(Long id, String fullName, String email, String dorm, String room,
                             long activeRequests, long totalRequests, boolean active) {}

    /** Admin edit of a student account: dorm, room and whether the account may sign in. */
    public record UpdateStudent(
            @NotBlank @Size(max = 10) String dorm,
            @NotBlank @Size(max = 20) String room,
            @NotNull Boolean active) {}

    // ---------- requests ----------

    public record CreateRequest(
            @NotBlank @Size(max = 120) String title,
            @Size(max = 2000) String description,
            @NotNull Category category,
            @NotNull Priority priority,
            @NotBlank @Size(max = 10) String dorm,
            @NotBlank @Size(max = 20) String room,
            Long workerId,
            LocalDate visitDate,
            Integer visitHour,
            List<String> photoUrls) {}

    public record RequestDto(Long id, String number, String title, String description,
                             Category category, Priority priority, RequestStatus status,
                             String dorm, String room,
                             Long reporterId, String reporterName,
                             WorkerDto worker, LocalDate visitDate, Integer visitHour,
                             Long incidentId, String incidentCode, Integer rating,
                             Instant createdAt, Instant updatedAt, Instant completedAt,
                             List<String> photoUrls,
                             String ratingFeedback, String reporterPhone) {}

    /** {@code note} (and photos) describe the work: required when a worker marks a task completed, optional otherwise. */
    public record StatusChange(@NotNull RequestStatus status, @Size(max = 1000) String note, List<String> photoUrls) {}

    public record Confirm(@Min(1) @Max(5) int rating, @Size(max = 500) String feedback) {}

    public record Assignment(
            @NotNull Long workerId,
            LocalDate visitDate,
            Integer visitHour,
            Priority priority) {}

    /** Bulk deletion of finished requests: by ids, or by age. {@code dryRun} only counts. */
    public record Purge(List<Long> ids, Integer olderThanDays, boolean includeCompleted, boolean dryRun) {}

    public record PurgeResult(int count, boolean deleted) {}

    public record Comment(@NotBlank @Size(max = 2000) String text, List<String> photoUrls) {}

    public record UpdateDto(Long id, String text, UpdateType type,
                            Long authorId, String authorName, Role authorRole, Instant createdAt,
                            List<String> photoUrls, RequestStatus toStatus) {}

    // ---------- incidents ----------

    /** One visit in a worker's agenda: when, where, what, for whom. */
    public record AgendaItem(Long id, String number, String title, String description, Category category, String categoryLabel,
                             Priority priority, RequestStatus status, LocalDate date, Integer hour, Integer endHour,
                             String dorm, String room, Integer floor, String placeType, String address,
                             String reporterName, String reporterPhone, String incidentCode, List<String> comments) {}

    /** {@code items}: visits in the requested period; {@code unscheduled}: tasks assigned without a time yet. */
    public record WorkerAgenda(LocalDate from, LocalDate to, List<AgendaItem> items, List<AgendaItem> unscheduled) {}

    public record CreateIncident(
            @NotBlank @Size(max = 120) String title,
            @NotBlank @Size(max = 120) String location,
            @Size(max = 1000) String description,
            @NotNull Priority priority,
            @NotNull Long workerId,
            @NotEmpty List<Long> requestIds) {}

    public record IncidentStatusChange(@NotNull IncidentStatus status) {}

    public record WorkerChange(@NotNull Long workerId) {}

    public record IncidentDto(Long id, String code, String title, String location, String description,
                              Priority priority, IncidentStatus status, WorkerDto worker,
                              List<RequestDto> requests,
                              Instant createdAt, Instant updatedAt, Instant resolvedAt,
                              List<SameProblemDto> sameProblem, boolean auto) {}

    /** For administrators: a student who said "I have the same problem" about an incident. */
    public record SameProblemDto(Long studentId, String studentName, String dorm, String room, Instant joinedAt) {}

    /**
     * What a student may see of an incident (US26). Deliberately small: no names, rooms or requests
     * of other residents, only how many students are affected.
     */
    public record KnownProblemDto(Long id, String code, String title, String location, String description,
                                  IncidentStatus status, long affected, boolean joined, String kind) {}

    // ---------- chat, notices, notifications ----------

    /** A private message to the dormitory office. Students send to their own conversation (studentId is ignored). */
    public record SendDirectMessage(
            Long studentId,
            @NotBlank @Size(max = 1000) String text,
            Long requestId) {}

    public record DirectMessageDto(Long id, String text, Long senderId, String senderName, Role senderRole,
                                   Long requestId, String requestNumber, String requestTitle,
                                   Instant createdAt, Instant readAt) {}

    public record ThreadDto(Long studentId, String studentName, String dorm, String room, boolean active,
                            List<DirectMessageDto> messages) {}

    public record ConversationDto(Long studentId, String studentName, String dorm, String room, boolean active,
                                  String lastText, Role lastSenderRole, Instant lastAt, long unread) {}

    /** Delete chosen messages ({@code ids}) or everything of a chat ({@code all}); {@code dorm} / {@code studentId} name the chat. */
    public record ClearRequest(List<Long> ids, boolean all, String dorm, Long studentId) {}

    public record DeletedDto(int count) {}

    public record ChatPost(@NotBlank @Size(max = 1000) String text, @Size(max = 10) String dorm) {}

    public record RoomChangeInput(@NotBlank @Size(max = 10) String dorm, @NotBlank @Size(max = 20) String room) {}

    public record RoomChangeDto(Long id, Long studentId, String studentName, String fromDorm, String fromRoom,
                                String toDorm, String toRoom, String status, Instant createdAt, Instant decidedAt) {}

    public record SendMessage(@NotBlank @Size(max = 1000) String text) {}

    public record ChatMessageDto(Long id, String text, Long authorId, String authorName,
                                 Role authorRole, String authorRoom, Instant createdAt, String dorm) {}

    public record ModerationEventDto(Long id, Long userId, String userName, Role userRole, String userRoom,
                                     String channel, String text, String reason, Instant createdAt) {}

    public record CreateNotice(@NotBlank @Size(max = 120) String title, @Size(max = 500) String body) {}

    public record NoticeDto(Long id, String title, String body, Instant createdAt) {}

    public record NotificationDto(Long id, String title, String text, Long requestId,
                                  boolean read, Instant createdAt) {}

    public record UnreadCount(long count) {}

    // ---------- statistics ----------

    public record DayCount(LocalDate date, long count) {}

    public record WorkerStats(Long id, String name, String specialty, long assigned, long resolved,
                              Double avgHours, Double avgRating) {}

    public record StatsDto(int days, long submitted, long resolved, long completed, long confirmed,
                           double resolutionRate, Double avgResolutionHours, Double avgRating, long ratedCount,
                           Map<Category, Long> byCategory, Map<RequestStatus, Long> byStatus,
                           Map<Category, Double> avgHoursByCategory,
                           List<DayCount> perDay, List<WorkerStats> workers, List<DayCount> resolvedPerDay) {}

    /** One worker's all-time load for the Statistics page. */
    public record WorkerLoad(Long id, String name, String specialty, boolean active, long activeRequests, long resolved,
                             Double avgHours, Double avgRating, long ratings) {}

    /** All-time totals, counted live from the database. */
    public record OverviewDto(long users, long students, long workers, long activeWorkers, long admins,
                              long requests, long active, long awaiting, long inProgress, long finished, long confirmed,
                              Double avgRating, long ratedCount,
                              Map<Category, Long> byCategory, Map<RequestStatus, Long> byStatus, List<WorkerLoad> workerLoad,
                              long chatMessages, long privateMessages, long incidents, long notices) {}
}