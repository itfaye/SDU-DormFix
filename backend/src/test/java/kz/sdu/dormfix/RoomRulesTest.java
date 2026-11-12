package kz.sdu.dormfix;

import kz.sdu.dormfix.exception.ApiException;
import kz.sdu.dormfix.service.Locations;
import kz.sdu.dormfix.service.Locations.RoomType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/** The numbering of a floor: 01-24 living rooms, 25-26 study rooms, 27-28 lounges, 29 the kitchen. */
class RoomRulesTest {

    @Test
    void everyFloorHasTwentyFourLivingRoomsTwoStudyRoomsTwoLoungesAndAKitchen() {
        for (int floor = Locations.FIRST_FLOOR; floor <= Locations.LAST_FLOOR; floor++) {
            int living = 0, study = 0, lounge = 0, kitchen = 0;
            for (int place = 1; place <= 29; place++) {
                String room = floor + String.format("%02d", place);
                assertEquals(room, Locations.room(room));
                assertEquals(floor, Locations.floor(room));
                switch (Locations.type(room)) {
                    case LIVING -> living++;
                    case STUDY -> study++;
                    case LOUNGE -> lounge++;
                    case KITCHEN -> kitchen++;
                }
            }
            assertEquals(24, living, "living rooms on floor " + floor);
            assertEquals(2, study);
            assertEquals(2, lounge);
            assertEquals(1, kitchen);
        }
    }

    @Test
    void theExamplesFromTheDormitoryOffice() {
        assertEquals(RoomType.LIVING, Locations.type("101"));
        assertEquals(RoomType.LIVING, Locations.type("124"));
        assertEquals(RoomType.STUDY, Locations.type("125"));
        assertEquals(RoomType.STUDY, Locations.type("126"));
        assertEquals(RoomType.LOUNGE, Locations.type("127"));
        assertEquals(RoomType.LOUNGE, Locations.type("128"));
        assertEquals(RoomType.KITCHEN, Locations.type("129"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "1", "12", "1234", "abc", "21a", "a21", "2 4", "100", "130", "199", "001", "014", "999-", "-12", "1.5", "２１４"})
    void notRealRoomsAreRefusedWithAMessageForTheRoomField(String value) {
        ApiException e = assertThrows(ApiException.class, () -> Locations.room(value));
        assertEquals("room", e.getField());
    }

    @Test
    void spacesAroundTheNumberAreIgnored() {
        assertEquals("214", Locations.room("  214 "));
    }

    @Test
    void studentsLiveOnlyInLivingRooms() {
        assertEquals("224", Locations.livingRoom("224"));
        for (String shared : new String[]{"225", "226", "227", "228", "229"}) {
            ApiException e = assertThrows(ApiException.class, () -> Locations.livingRoom(shared));
            assertEquals("room", e.getField());
        }
    }

    @Test
    void dormitoriesAreAbcd() {
        assertEquals("A", Locations.dorm("a"));
        assertEquals("B", Locations.dorm(" b "));
        assertEquals("C", Locations.dorm("C"));
        assertEquals("D", Locations.dorm("d"));
        for (String bad : new String[]{null, "", "E", "AB", "1", "Dorm A"}) {
            ApiException e = assertThrows(ApiException.class, () -> Locations.dorm(bad));
            assertEquals("dorm", e.getField());
        }
    }
}
