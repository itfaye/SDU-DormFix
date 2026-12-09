package kz.sdu.dormfix.service;

import kz.sdu.dormfix.domain.*;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import kz.sdu.dormfix.repository.UserRepository;
import kz.sdu.dormfix.repository.WorkerRatingRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Statistics, student directory, worker schedule, worker accounts and CSV export for administrators. */
@Service
@Transactional(readOnly = true)
public class AdminService {

    private final MaintenanceRequestRepository requests;
    private final UserService userService;
    private final BookingRules rules;
    private final UserRepository userRepo;
    private final PasswordEncoder encoder;
    private final NotificationService notifications;
    private final WorkerRatingRepository ratings;

    public AdminService(MaintenanceRequestRepository requests, UserService userService, BookingRules rules,
                        UserRepository userRepo, PasswordEncoder encoder, NotificationService notifications,
                        WorkerRatingRepository ratings) {
        this.ratings = ratings;
        this.notifications = notifications;
        this.requests = requests;
        this.userService = userService;
        this.rules = rules;
        this.userRepo = userRepo;
        this.encoder = encoder;
    }

    @Transactional
    public NewWorkerDto createWorker(CreateWorkerRequest dto) {
        if (userRepo.existsByEmailIgnoreCase(dto.email().trim())) {
            throw ApiException.conflict("An account with this email already exists");
        }
        String tempPassword = UUID.randomUUID().toString().substring(0, 8);
        User u = new User();
        u.setFullName(dto.fullName().trim());
        u.setEmail(dto.email().trim().toLowerCase());
        u.setPasswordHash(encoder.encode(tempPassword));
        u.setRole(Role.WORKER);
        u.setSpecialty(dto.specialty().trim());
        u.setCategories(new HashSet<>(dto.categories()));
        u = userRepo.save(u);
        return new NewWorkerDto(Mapper.user(u), tempPassword);
    }

    @Transactional(readOnly = true)
    public List<WorkerAdminDto> workersForAdmin() {
        return userService.workers().stream().map(AdminService::workerAdmin).toList();
    }

    private static WorkerAdminDto workerAdmin(User w) {
        return new WorkerAdminDto(w.getId(), w.getFullName(), w.getEmail(), w.getSpecialty(), w.getCategories(),
                w.isAvailable(), w.isActive());
    }

    /**
     * Edits a worker: name, specialization, categories, availability for booking and whether the account may sign in.
     * Deactivating keeps the worker's request history; open requests stay assigned until the administrator moves them.
     */
    @Transactional
    public WorkerAdminDto updateWorker(Long id, UpdateWorkerRequest dto) {
        User w = userService.getWorker(id);
        w.setFullName(dto.fullName().trim());
        w.setSpecialty(dto.specialty().trim());
        w.setCategories(new HashSet<>(dto.categories()));
        w.setAvailable(dto.available());
        w.setActive(dto.active());
        return workerAdmin(w);
    }

    /** A new temporary password for a worker who lost theirs; every session they had is closed. */
    @Transactional
    public NewWorkerDto resetWorkerPassword(Long id) {
        User w = userService.getWorker(id);
        String tempPassword = UUID.randomUUID().toString().substring(0, 10);
        w.setPasswordHash(encoder.encode(tempPassword));
        w.setTokenVersion(w.getTokenVersion() + 1);
        return new NewWorkerDto(Mapper.user(w), tempPassword);
    }

    public StatsDto stats(int days) {
        days = Math.max(1, Math.min(days, 365));
        LocalDate firstDay = rules.today().minusDays(days - 1L);
        Instant since = firstDay.atStartOfDay(rules.zone()).toInstant();
        List<MaintenanceRequest> list = requests.findByCreatedAtGreaterThanEqual(since);

        List<MaintenanceRequest> resolved = list.stream().filter(r -> r.getStatus().isResolved()).toList();
        long completed = resolved.stream().filter(r -> r.getStatus() == RequestStatus.COMPLETED).count();
        // Ratings come from their own permanent records, so deleting finished requests never changes them.
        List<WorkerRating> rated = ratings.findByCreatedAtGreaterThanEqual(since);

        Map<Category, Long> byCategory = new EnumMap<>(Category.class);
        Map<Category, Double> hoursByCategory = new EnumMap<>(Category.class);
        for (Category c : Category.values()) {
            byCategory.put(c, list.stream().filter(r -> r.getCategory() == c).count());
            Double h = avg(resolved.stream().filter(r -> r.getCategory() == c).toList(), AdminService::hours);
            if (h != null) hoursByCategory.put(c, h);
        }
        Map<RequestStatus, Long> byStatus = new EnumMap<>(RequestStatus.class);
        for (RequestStatus s : RequestStatus.values()) {
            byStatus.put(s, list.stream().filter(r -> r.getStatus() == s).count());
        }

        Map<LocalDate, Long> counts = list.stream().collect(Collectors.groupingBy(
                r -> LocalDate.ofInstant(r.getCreatedAt(), rules.zone()), Collectors.counting()));
        List<DayCount> perDay = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            LocalDate d = firstDay.plusDays(i);
            perDay.add(new DayCount(d, counts.getOrDefault(d, 0L)));
        }

        List<WorkerStats> workers = userService.workers().stream().map(w -> {
            List<MaintenanceRequest> mine = list.stream()
                    .filter(r -> r.getWorker() != null && r.getWorker().getId().equals(w.getId())).toList();
            List<MaintenanceRequest> done = mine.stream().filter(r -> r.getStatus().isResolved()).toList();
            return new WorkerStats(w.getId(), w.getFullName(), w.getSpecialty(), mine.size(), done.size(),
                    avg(done, AdminService::hours), avgRating(rated.stream().filter(x -> x.getWorker().getId().equals(w.getId())).toList()));
        }).toList();

        Map<LocalDate, Long> doneCounts = requests.findAll().stream()
                .filter(r -> r.getStatus().isResolved() && r.getCompletedAt() != null && !r.getCompletedAt().isBefore(since))
                .collect(Collectors.groupingBy(r -> LocalDate.ofInstant(r.getCompletedAt(), rules.zone()), Collectors.counting()));
        List<DayCount> resolvedPerDay = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            LocalDate d = firstDay.plusDays(i);
            resolvedPerDay.add(new DayCount(d, doneCounts.getOrDefault(d, 0L)));
        }

        double rate = list.isEmpty() ? 0 : (double) resolved.size() / list.size();
        return new StatsDto(days, list.size(), resolved.size(), completed, resolved.size() - completed,
                rate, avg(resolved, AdminService::hours), avgRating(rated), rated.size(),
                byCategory, byStatus, hoursByCategory, perDay, workers, resolvedPerDay);
    }

    public List<StudentDto> students() {
        Map<Long, List<MaintenanceRequest>> byReporter = requests.findAll().stream()
                .collect(Collectors.groupingBy(r -> r.getReporter().getId()));
        return userService.students().stream()
                .map(s -> studentDto(s, byReporter.getOrDefault(s.getId(), List.of())))
                .sorted(Comparator.comparingLong(StudentDto::totalRequests).reversed()).toList();
    }

    private static StudentDto studentDto(User s, List<MaintenanceRequest> mine) {
        long active = mine.stream().filter(r -> r.getStatus() != RequestStatus.CONFIRMED).count();
        return new StudentDto(s.getId(), s.getFullName(), s.getEmail(), s.getDorm(), s.getRoom(),
                active, mine.size(), s.isActive());
    }

    /**
     * Changes a student's dormitory and room and activates or deactivates the account.
     * A deactivated account cannot sign in, but its requests stay in the history.
     */
    @Transactional
    public StudentDto updateStudent(Long id, UpdateStudent dto) {
        User s = userRepo.findById(id).filter(u -> u.getRole() == Role.STUDENT)
                .orElseThrow(() -> ApiException.notFound("Student"));
        String dorm = Locations.dorm(dto.dorm());
        String room = Locations.livingRoom(dto.room());

        boolean moved = !dorm.equals(s.getDorm()) || !room.equals(s.getRoom());
        s.setDorm(dorm);
        s.setRoom(room);
        s.setActive(dto.active());
        if (moved && s.isActive()) {
            notifications.notify(s, "Your room was updated",
                    "The dormitory office changed your room to Dorm " + dorm + ", room " + room + ".", null);
        }
        return studentDto(s, requests.findByReporter_IdOrderByCreatedAtDesc(s.getId()));
    }

    public List<WorkerSchedule> schedule(int days) {
        days = Math.max(1, Math.min(days, BookingRules.BOOKING_DAYS));
        LocalDate from = rules.today();
        LocalDate to = from.plusDays(days - 1L);
        List<MaintenanceRequest> booked = requests.findByVisitDateBetween(from, to);
        int capacity = BookingRules.HOURS.size();
        List<WorkerSchedule> result = new ArrayList<>();
        for (User w : userService.workers().stream().filter(User::isActive).toList()) {
            List<DayLoad> loads = new ArrayList<>();
            for (int i = 0; i < days; i++) {
                LocalDate d = from.plusDays(i);
                int n = (int) booked.stream().filter(r -> r.getWorker() != null
                        && r.getWorker().getId().equals(w.getId()) && d.equals(r.getVisitDate())).count();
                loads.add(new DayLoad(d, n, capacity, 0));
            }
            result.add(new WorkerSchedule(Mapper.worker(w), loads));
        }
        return result;
    }

    public String exportCsv(int days) {
        LocalDate firstDay = rules.today().minusDays(Math.max(1, days) - 1L);
        Instant since = firstDay.atStartOfDay(rules.zone()).toInstant();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(rules.zone());
        StringBuilder sb = new StringBuilder("\uFEFF"); // BOM so Excel opens UTF-8 correctly
        sb.append("Number,Title,Category,Dorm,Room,Priority,Status,Reporter,Worker,Created,Visit,Hours to complete,Rating\r\n");
        requests.findByCreatedAtGreaterThanEqual(since).stream()
                .sorted(Comparator.comparing(MaintenanceRequest::getCreatedAt))
                .forEach(r -> sb.append(String.join(",",
                        csv(Mapper.number(r)), csv(r.getTitle()), csv(r.getCategory().getLabel()), csv(r.getDorm()),
                        csv(r.getRoom()), csv(r.getPriority().name()), csv(r.getStatus().getLabel()),
                        csv(r.getReporter().getFullName()), csv(r.getWorker() == null ? "" : r.getWorker().getFullName()),
                        csv(fmt.format(r.getCreatedAt())),
                        csv(r.hasVisit() ? r.getVisitDate() + " " + String.format("%02d:00", r.getVisitHour()) : ""),
                        csv(r.getStatus().isResolved() ? String.valueOf(Math.round(hours(r))) : ""),
                        csv(r.getRating() == null ? "" : String.valueOf(r.getRating()))))
                        .append("\r\n"));
        return sb.toString();
    }

    private static double hours(MaintenanceRequest r) {
        Instant end = r.getCompletedAt() != null ? r.getCompletedAt() : r.getUpdatedAt();
        return Duration.between(r.getCreatedAt(), end).toMinutes() / 60.0;
    }

    private static Double avg(List<MaintenanceRequest> list, Function<MaintenanceRequest, Double> f) {
        return list.isEmpty() ? null : list.stream().mapToDouble(f::apply).average().orElse(0);
    }

    private static Double avgRating(List<WorkerRating> list) {
        OptionalDouble d = list.stream().mapToInt(WorkerRating::getRating).average();
        return d.isPresent() ? d.getAsDouble() : null;
    }

    /** Student directory as CSV (same columns as the Students page). */
    public String exportStudentsCsv() {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Name,E-mail,Dorm,Room,Active requests,All requests,Account\r\n");
        students().forEach(s -> sb.append(String.join(",",
                csv(s.fullName()), csv(s.email()), csv(s.dorm()), csv(s.room()),
                String.valueOf(s.activeRequests()), String.valueOf(s.totalRequests()),
                csv(s.active() ? "Active" : "Deactivated"))).append("\r\n"));
        return sb.toString();
    }

    /**
     * Quotes a CSV cell. Text that a spreadsheet would read as a formula (starts with = + - @ or a control
     * character) gets a leading apostrophe, so a request titled "=HYPERLINK(...)" stays plain text in Excel.
     */
    static String csv(String v) {
        String s = v == null ? "" : v;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
