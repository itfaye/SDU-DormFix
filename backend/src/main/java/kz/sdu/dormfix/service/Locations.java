package kz.sdu.dormfix.service;

import kz.sdu.dormfix.exception.ApiException;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Where things are in a dormitory building.
 *
 * <p>Dormitories are A, B, C and D. A room number has three digits: the first is the floor (1-9), the last two are the
 * place on that floor. Every floor looks the same:
 * <ul>
 *   <li>01-24: living rooms (101-124 on the first floor)</li>
 *   <li>25-26: study rooms (125, 126)</li>
 *   <li>27-28: lounges / rest rooms (127, 128)</li>
 *   <li>29: the kitchen (129)</li>
 * </ul>
 */
public final class Locations {

    public static final Set<String> DORMS = Set.of("A", "B", "C", "D");
    public static final int FIRST_FLOOR = 1;
    public static final int LAST_FLOOR = 9;

    private static final Pattern THREE_DIGITS = Pattern.compile("^\\d{3}$");

    public enum RoomType {
        LIVING("Living room"), STUDY("Study room"), LOUNGE("Lounge"), KITCHEN("Kitchen");

        private final String label;

        RoomType(String label) { this.label = label; }

        public String getLabel() { return label; }
    }

    /** Women live in blocks A and B, men in blocks C and D. */
    public static Set<String> blocksFor(kz.sdu.dormfix.domain.Gender gender) {
        if (gender == null) return DORMS;
        return gender == kz.sdu.dormfix.domain.Gender.FEMALE ? Set.of("A", "B") : Set.of("C", "D");
    }

    /** The gender a block is meant for. */
    public static kz.sdu.dormfix.domain.Gender genderOfBlock(String dorm) {
        return "A".equals(dorm) || "B".equals(dorm) ? kz.sdu.dormfix.domain.Gender.FEMALE : kz.sdu.dormfix.domain.Gender.MALE;
    }

    /** The student's gender: the stored one, or for older accounts the one their block is meant for. */
    public static kz.sdu.dormfix.domain.Gender genderOf(kz.sdu.dormfix.domain.User u) {
        if (u.getGender() != null) return u.getGender();
        return u.getDorm() == null || u.getDorm().isBlank() ? null : genderOfBlock(u.getDorm());
    }

    /** A block the given student may live in (their gender decides); returns it upper-cased. */
    public static String dormFor(kz.sdu.dormfix.domain.Gender gender, String value) {
        String d = dorm(value);
        if (gender != null && !blocksFor(gender).contains(d)) {
            throw ApiException.badRequest(gender == kz.sdu.dormfix.domain.Gender.FEMALE
                    ? "Women live in blocks A and B" : "Men live in blocks C and D").forField("dorm");
        }
        return d;
    }

    private Locations() {}

    /** A dormitory letter, upper-cased: "b" becomes "B". */
    public static String dorm(String value) {
        String d = value == null ? "" : value.trim().toUpperCase();
        if (!DORMS.contains(d)) {
            throw ApiException.badRequest("Choose dormitory A, B, C or D").forField("dorm");
        }
        return d;
    }

    /** Any room of a floor: a living room, a study room, a lounge or the kitchen. */
    public static String room(String value) {
        String r = value == null ? "" : value.trim();
        if (!THREE_DIGITS.matcher(r).matches()) {
            throw ApiException.badRequest("Enter the room as three digits, for example 214").forField("room");
        }
        int floor = r.charAt(0) - '0';
        int place = Integer.parseInt(r.substring(1));
        if (floor < FIRST_FLOOR || floor > LAST_FLOOR) {
            throw ApiException.badRequest("There are floors 1 to " + LAST_FLOOR + ", so the room starts with 1 to " + LAST_FLOOR)
                    .forField("room");
        }
        if (place < 1 || place > 29) {
            throw ApiException.badRequest("Rooms on a floor end in 01 to 29, for example " + floor + "05 or " + floor + "29")
                    .forField("room");
        }
        return r;
    }

    /** The room where a student lives: one of the 24 living rooms of a floor (01-24). */
    public static String livingRoom(String value) {
        String r = room(value);
        if (type(r) != RoomType.LIVING) {
            throw ApiException.badRequest("Students live in rooms " + r.charAt(0) + "01 to " + r.charAt(0)
                    + "24. " + r + " is a " + type(r).getLabel().toLowerCase()).forField("room");
        }
        return r;
    }

    /** What kind of place a valid room number is. */
    public static RoomType type(String room) {
        int place = Integer.parseInt(room.substring(1));
        if (place <= 24) return RoomType.LIVING;
        if (place <= 26) return RoomType.STUDY;
        if (place <= 28) return RoomType.LOUNGE;
        return RoomType.KITCHEN;
    }

    public static int floor(String room) {
        return room.charAt(0) - '0';
    }
}
