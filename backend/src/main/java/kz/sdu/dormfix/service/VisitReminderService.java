package kz.sdu.dormfix.service;

import kz.sdu.dormfix.domain.MaintenanceRequest;
import kz.sdu.dormfix.domain.RequestStatus;
import kz.sdu.dormfix.repository.MaintenanceRequestRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Reminds a worker once about each visit during the hour before it starts
 * (a visit at 14:00 is announced any time from 13:00). Booking inside that hour reminds at once.
 */
@Service
public class VisitReminderService {

    private static final List<RequestStatus> TO_REMIND = List.of(RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS);

    private final MaintenanceRequestRepository requests;
    private final NotificationService notifications;
    private final BookingRules rules;

    public VisitReminderService(MaintenanceRequestRepository requests, NotificationService notifications, BookingRules rules) {
        this.requests = requests;
        this.notifications = notifications;
        this.rules = rules;
    }

    @Scheduled(fixedRate = 60_000, initialDelay = 30_000)
    public void run() {
        remind(rules.today(), LocalTime.now(rules.zone()).getHour());
    }

    /** Sends the reminders due when it is {@code hourNow} o'clock on {@code today}; returns how many were sent. */
    @Transactional
    public int remind(LocalDate today, int hourNow) {
        List<MaintenanceRequest> due = requests.findByVisitDateAndVisitHourAndVisitRemindedFalseAndStatusIn(today, hourNow + 1, TO_REMIND);
        for (MaintenanceRequest r : due) {
            if (r.getWorker() != null) {
                notifications.notify(r.getWorker(), "Visit at " + String.format("%02d:00", r.getVisitHour()),
                        r.getTitle() + " · Dorm " + r.getDorm() + ", room " + r.getRoom(), r.getId());
            }
            r.setVisitReminded(true);
        }
        return due.size();
    }
}
