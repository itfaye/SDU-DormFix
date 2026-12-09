package kz.sdu.dormfix.web;

import kz.sdu.dormfix.domain.Category;
import kz.sdu.dormfix.domain.MaintenanceRequest;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import kz.sdu.dormfix.config.AuthUser;
import kz.sdu.dormfix.service.AdminService;
import kz.sdu.dormfix.service.AgendaService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import kz.sdu.dormfix.service.ScheduleService;
import kz.sdu.dormfix.service.BookingRules;
import kz.sdu.dormfix.service.Mapper;
import kz.sdu.dormfix.service.UserService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/** Categories, workers and their free time slots (used by the booking form). */
@RestController
@RequestMapping("/api")
public class WorkerController {

    private final UserService userService;
    private final MaintenanceRequestRepository requests;
    private final BookingRules rules;
    private final AdminService adminService;
    private final ScheduleService schedules;
    private final AgendaService agenda;

    public WorkerController(UserService userService, MaintenanceRequestRepository requests,
                            BookingRules rules, AdminService adminService, ScheduleService schedules, AgendaService agenda) {
        this.agenda = agenda;
        this.schedules = schedules;
        this.userService = userService;
        this.requests = requests;
        this.rules = rules;
        this.adminService = adminService;
    }

    /** Every category with the worker who is booked for it (null = admin assigns manually). */
    @GetMapping("/categories")
    @Transactional(readOnly = true)
    public List<CategoryDto> categories() {
        List<User> workers = userService.workers();
        return Arrays.stream(Category.values()).map(c -> new CategoryDto(c, c.getLabel(),
                workers.stream().filter(w -> w.isActive() && w.isAvailable() && w.getCategories().contains(c)).findFirst().map(Mapper::worker).orElse(null)))
                .toList();
    }

    @GetMapping("/workers")
    @Transactional(readOnly = true)
    public List<WorkerDto> workers() {
        return userService.workers().stream().filter(User::isActive).map(Mapper::worker).toList();
    }

    /** Hours that are already booked (or already passed) on a given day. */
    @GetMapping("/workers/{id}/slots")
    @Transactional(readOnly = true)
    public SlotsDto slots(@PathVariable Long id,
                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        userService.getWorker(id);
        List<Integer> taken = requests.findByWorker_IdAndVisitDate(id, date).stream()
                .map(MaintenanceRequest::getVisitHour).toList();
        List<Integer> unavailable = BookingRules.HOURS.stream()
                .filter(h -> taken.contains(h) || rules.isPast(date, h) || schedules.isBlocked(id, date, h)).toList();
        return new SlotsDto(id, date, BookingRules.HOURS, unavailable);
    }

    /** Administrators: the whole team at a glance (load, busy now, next visit, next free hour). */
    @GetMapping("/workers/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public List<WorkerOverview> overview() {
        return schedules.overview();
    }

    /** Administrators: one worker's next 7 days hour by hour. */
    @GetMapping("/workers/{id}/week")
    @PreAuthorize("hasRole('ADMIN')")
    public WorkerWeek week(@PathVariable Long id) {
        return schedules.week(id);
    }

    /** Administrators: block free hours of a day (sick day, training) or release them again. */
    @PutMapping("/workers/{id}/blocks")
    @PreAuthorize("hasRole('ADMIN')")
    public BlockResult blocks(@PathVariable Long id, @RequestBody BlockInput in) {
        return schedules.setBlocked(id, in);
    }

    @GetMapping("/workers/schedule")
    @PreAuthorize("hasAnyRole('ADMIN','WORKER')")
    public List<WorkerSchedule> schedule(@RequestParam(defaultValue = "7") int days) {
        return adminService.schedule(days);
    }

    /** Workers: their own visits between two dates (today, a week or a month), plus tasks still waiting for a time. */
    @GetMapping("/worker/agenda")
    @PreAuthorize("hasRole('WORKER')")
    public WorkerAgenda agenda(@AuthenticationPrincipal AuthUser me,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return agenda.agenda(me, from, to);
    }

    /** Workers: the same visits as a calendar file (Google Calendar, Outlook, phone calendars). */
    @GetMapping("/worker/agenda.ics")
    @PreAuthorize("hasRole('WORKER')")
    public org.springframework.http.ResponseEntity<byte[]> calendar(@AuthenticationPrincipal AuthUser me,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate start = from != null ? from : rules.today();
        LocalDate end = to != null ? to : start.plusDays(60);
        return org.springframework.http.ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"dormfix-visits.ics\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/calendar;charset=UTF-8"))
                .body(agenda.calendar(me, start, end).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
