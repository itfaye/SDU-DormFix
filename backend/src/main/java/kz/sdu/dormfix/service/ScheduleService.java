package kz.sdu.dormfix.service;

import kz.sdu.dormfix.domain.MaintenanceRequest;
import kz.sdu.dormfix.domain.User;
import kz.sdu.dormfix.domain.WorkerBlock;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import kz.sdu.dormfix.repository.WorkerBlockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.*;

/**
 * The team schedule for administrators: how loaded every worker is, when they are busy or free, and time off.
 * A slot is one hour from {@link BookingRules#HOURS}; it is booked by a request or blocked by an administrator.
 */
@Service
@Transactional(readOnly = true)
public class ScheduleService {

    private static final int HORIZON = 7;

    private final MaintenanceRequestRepository requests;
    private final WorkerBlockRepository blocks;
    private final UserService userService;
    private final BookingRules rules;

    public ScheduleService(MaintenanceRequestRepository requests, WorkerBlockRepository blocks,
                           UserService userService, BookingRules rules) {
        this.requests = requests;
        this.blocks = blocks;
        this.userService = userService;
        this.rules = rules;
    }

    /** Is this worker blocked at this time? (used by booking checks) */
    public boolean isBlocked(Long workerId, LocalDate date, int hour) {
        return blocks.existsByWorker_IdAndDateAndHour(workerId, date, hour);
    }

    // ---------- one worker, a week in detail ----------

    public WorkerWeek week(Long workerId) {
        User w = userService.getWorker(workerId);
        LocalDate from = rules.today(), to = from.plusDays(HORIZON - 1L);
        Map<String, MaintenanceRequest> booked = new HashMap<>();
        for (MaintenanceRequest r : requests.findByVisitDateBetween(from, to)) {
            if (r.getWorker() != null && r.getWorker().getId().equals(workerId) && r.getVisitHour() != null) {
                booked.put(r.getVisitDate() + "@" + r.getVisitHour(), r);
            }
        }
        Set<String> blocked = new HashSet<>();
        blocks.findByWorker_IdAndDateBetween(workerId, from, to).forEach(b -> blocked.add(b.getDate() + "@" + b.getHour()));

        List<DayPlan> days = new ArrayList<>();
        for (int i = 0; i < HORIZON; i++) {
            LocalDate d = from.plusDays(i);
            List<SlotInfo> slots = new ArrayList<>();
            int nb = 0, nx = 0, nf = 0;
            for (int h : BookingRules.HOURS) {
                String key = d + "@" + h;
                boolean past = rules.isPast(d, h);
                MaintenanceRequest r = booked.get(key);
                if (r != null) {
                    slots.add(new SlotInfo(h, "BOOKED", past, new SlotRequest(r.getId(), Mapper.number(r), r.getTitle(),
                            r.getReporter().getFullName(), r.getDorm(), r.getRoom(), r.getStatus())));
                    nb++;
                } else if (blocked.contains(key)) {
                    slots.add(new SlotInfo(h, "BLOCKED", past, null));
                    nx++;
                } else {
                    slots.add(new SlotInfo(h, past ? "PAST" : "FREE", past, null));
                    if (!past) nf++;
                }
            }
            days.add(new DayPlan(d, slots, nb, nx, nf));
        }
        return new WorkerWeek(Mapper.worker(w), days);
    }

    // ---------- the whole team at a glance ----------

    public List<WorkerOverview> overview() {
        ZonedDateTime now = ZonedDateTime.now(rules.zone());
        LocalDate today = now.toLocalDate();
        int hourNow = now.toLocalTime().getHour();
        LocalDate to = today.plusDays(HORIZON - 1L);
        List<MaintenanceRequest> all = requests.findByVisitDateBetween(today, to);
        List<WorkerBlock> allBlocks = blocks.findByDateBetween(today, to);
        int capacity = BookingRules.HOURS.size();

        List<WorkerOverview> result = new ArrayList<>();
        for (User w : userService.workers().stream().filter(User::isActive).toList()) {
            Map<String, MaintenanceRequest> mine = new HashMap<>();
            all.stream().filter(r -> r.getWorker() != null && r.getWorker().getId().equals(w.getId()) && r.getVisitHour() != null)
                    .forEach(r -> mine.put(r.getVisitDate() + "@" + r.getVisitHour(), r));
            Set<String> off = new HashSet<>();
            allBlocks.stream().filter(b -> b.getWorker().getId().equals(w.getId()))
                    .forEach(b -> off.add(b.getDate() + "@" + b.getHour()));

            List<DayLoad> loads = new ArrayList<>();
            int wb = 0, wx = 0, wf = 0;
            VisitRef next = null;
            Long minutes = null;
            SlotRef nextFree = null;
            for (int i = 0; i < HORIZON; i++) {
                LocalDate d = today.plusDays(i);
                int nb = 0, nx = 0;
                for (int h : BookingRules.HOURS) {
                    String key = d + "@" + h;
                    MaintenanceRequest r = mine.get(key);
                    boolean future = !rules.isPast(d, h);
                    if (r != null) {
                        nb++;
                        if (future && next == null && r.getStatus().isActive()) {
                            next = new VisitRef(r.getId(), Mapper.number(r), r.getTitle(), d, h);
                            minutes = Math.max(0, Duration.between(now, d.atTime(LocalTime.of(h, 0)).atZone(rules.zone())).toMinutes());
                        }
                    } else if (off.contains(key)) {
                        nx++;
                    } else if (future) {
                        wf++;
                        if (nextFree == null) nextFree = new SlotRef(d, h);
                    }
                }
                wb += nb;
                wx += nx;
                loads.add(new DayLoad(d, nb, capacity, nx));
            }
            boolean busyNow = mine.containsKey(today + "@" + hourNow);
            boolean blockedNow = off.contains(today + "@" + hourNow);
            result.add(new WorkerOverview(Mapper.worker(w), loads, wb, wf, wx, busyNow, blockedNow, next, minutes, nextFree));
        }
        return result;
    }

    // ---------- time off ----------

    /** Blocks free hours of a day (or releases blocked ones). Booked hours are never touched: they are returned as skipped. */
    @Transactional
    public BlockResult setBlocked(Long workerId, BlockInput in) {
        User w = userService.getWorker(workerId);
        if (in.date() == null || in.hours() == null || in.hours().isEmpty()) throw ApiException.badRequest("Choose a day and at least one hour");
        if (in.date().isBefore(rules.today()) || in.date().isAfter(rules.today().plusDays(BookingRules.BOOKING_DAYS))) {
            throw ApiException.badRequest("Choose a day within the next " + BookingRules.BOOKING_DAYS + " days");
        }
        int changed = 0;
        List<Integer> skipped = new ArrayList<>();
        for (int h : new TreeSet<>(in.hours())) {
            if (!BookingRules.HOURS.contains(h)) throw ApiException.badRequest("Unknown hour " + h);
            if (in.blocked()) {
                boolean booked = requests.existsByWorker_IdAndVisitDateAndVisitHour(workerId, in.date(), h);
                if (booked || rules.isPast(in.date(), h)) { skipped.add(h); continue; }
                if (!blocks.existsByWorker_IdAndDateAndHour(workerId, in.date(), h)) {
                    blocks.save(new WorkerBlock(w, in.date(), h));
                    changed++;
                }
            } else {
                var b = blocks.findByWorker_IdAndDateAndHour(workerId, in.date(), h);
                if (b.isPresent()) { blocks.delete(b.get()); changed++; }
            }
        }
        return new BlockResult(changed, skipped);
    }
}
