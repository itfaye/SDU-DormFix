package kz.sdu.dormfix.service;

import kz.sdu.dormfix.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/** Working hours and booking limits for worker visits. */
@Component
public class BookingRules {

    /** Start hours of one-hour visit slots (13:00 is lunch). */
    public static final List<Integer> HOURS = List.of(9, 10, 11, 12, 14, 15, 16, 17);

    /** How many days ahead a student can book. */
    public static final int BOOKING_DAYS = 14;

    private final ZoneId zone;

    public BookingRules(@Value("${app.zone}") String zone) {
        this.zone = ZoneId.of(zone);
    }

    public ZoneId zone() { return zone; }

    public LocalDate today() { return LocalDate.now(zone); }

    public boolean isPast(LocalDate date, int hour) {
        LocalDate today = today();
        return date.isBefore(today) || (date.equals(today) && hour <= LocalTime.now(zone).getHour());
    }

    public void validate(LocalDate date, Integer hour) {
        if (date == null || hour == null) throw ApiException.badRequest("Choose both a day and a time for the visit");
        if (!HOURS.contains(hour)) throw ApiException.badRequest("Choose a visit time between 09:00 and 18:00 (13:00 is the lunch break)");
        if (isPast(date, hour)) throw ApiException.badRequest("This time has already passed");
        if (date.isAfter(today().plusDays(BOOKING_DAYS))) {
            throw ApiException.badRequest("Visits can be booked up to " + BOOKING_DAYS + " days ahead");
        }
    }
}
