package kz.sdu.dormfix.web;

import kz.sdu.dormfix.domain.Category;
import kz.sdu.dormfix.domain.MaintenanceRequest;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import kz.sdu.dormfix.service.AdminService;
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

    public WorkerController(UserService userService, MaintenanceRequestRepository requests,
                            BookingRules rules, AdminService adminService) {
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
                .filter(h -> taken.contains(h) || rules.isPast(date, h)).toList();
        return new SlotsDto(id, date, BookingRules.HOURS, unavailable);
    }

    @GetMapping("/workers/schedule")
    @PreAuthorize("hasAnyRole('ADMIN','WORKER')")
    public List<WorkerSchedule> schedule(@RequestParam(defaultValue = "7") int days) {
        return adminService.schedule(days);
    }
}
