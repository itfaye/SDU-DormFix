package kz.sdu.dormfix.service;

import kz.sdu.dormfix.domain.*;
import kz.sdu.dormfix.dto.Dtos.*;
import kz.sdu.dormfix.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/** All-time figures for the Statistics page, counted live from the database on every call. */
@Service
@Transactional(readOnly = true)
public class OverviewService {

    private final MaintenanceRequestRepository requests;
    private final WorkerRatingRepository ratings;
    private final UserService userService;
    private final ChatMessageRepository chat;
    private final DirectMessageRepository direct;
    private final IncidentRepository incidents;
    private final NoticeRepository notices;

    public OverviewService(MaintenanceRequestRepository requests, WorkerRatingRepository ratings, UserService userService,
                           ChatMessageRepository chat, DirectMessageRepository direct, IncidentRepository incidents,
                           NoticeRepository notices) {
        this.requests = requests;
        this.ratings = ratings;
        this.userService = userService;
        this.chat = chat;
        this.direct = direct;
        this.incidents = incidents;
        this.notices = notices;
    }

    public OverviewDto overview() {
        List<MaintenanceRequest> all = requests.findAll();
        List<User> workers = userService.workers();
        long students = userService.students().size();
        long admins = userService.admins().size();

        Map<RequestStatus, Long> byStatus = new EnumMap<>(RequestStatus.class);
        for (RequestStatus s : RequestStatus.values()) byStatus.put(s, all.stream().filter(r -> r.getStatus() == s).count());
        Map<Category, Long> byCategory = new EnumMap<>(Category.class);
        for (Category c : Category.values()) byCategory.put(c, all.stream().filter(r -> r.getCategory() == c).count());

        List<WorkerRating> allRatings = ratings.findAll();
        OptionalDouble avg = allRatings.stream().mapToInt(WorkerRating::getRating).average();

        List<WorkerLoad> load = workers.stream().map(w -> {
            List<MaintenanceRequest> mine = all.stream()
                    .filter(r -> r.getWorker() != null && r.getWorker().getId().equals(w.getId())).toList();
            List<MaintenanceRequest> done = mine.stream().filter(r -> r.getStatus().isResolved()).toList();
            OptionalDouble hours = done.stream().mapToDouble(r -> Duration.between(r.getCreatedAt(),
                    r.getCompletedAt() != null ? r.getCompletedAt() : r.getUpdatedAt()).toMinutes() / 60.0).average();
            List<WorkerRating> rs = allRatings.stream().filter(x -> x.getWorker().getId().equals(w.getId())).toList();
            OptionalDouble wr = rs.stream().mapToInt(WorkerRating::getRating).average();
            return new WorkerLoad(w.getId(), w.getFullName(), w.getSpecialty(), w.isActive(),
                    mine.stream().filter(r -> r.getStatus().isActive()).count(), done.size(),
                    hours.isPresent() ? hours.getAsDouble() : null, wr.isPresent() ? wr.getAsDouble() : null, rs.size());
        }).sorted(Comparator.comparingLong(WorkerLoad::activeRequests).reversed().thenComparing(WorkerLoad::name)).toList();

        long active = all.stream().filter(r -> r.getStatus().isActive()).count();
        return new OverviewDto(
                students + admins + workers.size(), students, workers.size(), workers.stream().filter(User::isActive).count(), admins,
                all.size(), active, byStatus.get(RequestStatus.NEW), byStatus.get(RequestStatus.IN_PROGRESS),
                all.stream().filter(r -> r.getStatus().isResolved()).count(), byStatus.get(RequestStatus.CONFIRMED),
                avg.isPresent() ? avg.getAsDouble() : null, allRatings.size(),
                byCategory, byStatus, load,
                chat.count(), direct.count(), incidents.count(), notices.count());
    }
}
