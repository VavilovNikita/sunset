package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.entity.StaffBotSettingsEntity;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.NotificationLanguage;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.RoomConflict;
import com.sunsetbeach.model.RoomConflictKind;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The Today board's room conflicts, one by one, and the morning summary's block made of the same list. */
class RoomConflictsTests extends RoomScenarioTestBase {

    @Autowired private StaffSummaryService summaryService;
    @Autowired private StaffBotSettingsService settingsService;

    private List<RoomConflict> conflicts() {
        return occupancyService.getTodayBoard().getRoomConflicts().stream()
                .filter(c -> bookingIds.contains(c.getBookingId()))
                .toList();
    }

    private static RoomConflict only(List<RoomConflict> conflicts, RoomConflictKind kind) {
        return conflicts.stream().filter(c -> c.getKind() == kind).findFirst().orElseThrow();
    }

    @Test
    void anOrdinaryDayHasNone() {
        Type type = type(2);
        arrived(booking(type, 0, "Stays", TODAY.minusDays(1), TODAY.plusDays(2)));
        booking(type, 1, "Arrives", TODAY, TODAY.plusDays(2));

        assertThat(conflicts()).isEmpty();
    }

    @Test
    void everyKindOfLine_namesTheBookingToActOn() {
        Type type = type(8);
        // Booked while the room was expected to be free: whoever overstays is checked in only afterwards.
        Booking overdue = booking(type, 0, "Overdue", TODAY.minusDays(4), TODAY.minusDays(1));
        booking(type, 0, "Into Overdue", TODAY, TODAY.plusDays(2));
        overdue = arrived(overdue);

        Booking leaving = arrived(booking(type, 1, "Leaving", TODAY.minusDays(2), TODAY));
        booking(type, 1, "Into Turnover", TODAY, TODAY.plusDays(2));

        Booking holder = booking(type, 2, "Holder", TODAY.minusDays(3), TODAY.minusDays(1));
        Booking mover = booking(type, 3, "Mover", TODAY.minusDays(2), TODAY.plusDays(3));
        mover = bookingService.relocate(mover.getId(),
                new RelocationInput(TODAY.toString(), type.id()).roomUnitId(type.unit(2).getId()));
        holder = arrived(holder);
        mover = arrived(mover);

        Booking waiting = booking(type, 4, "Waiting", TODAY.minusDays(2), TODAY.plusDays(3));
        waiting = arrived(bookingService.relocate(waiting.getId(), new RelocationInput(TODAY.toString(), type.id())));

        Booking roomless = unassigned(type, "Roomless", TODAY, TODAY.plusDays(2));

        List<RoomConflict> found = conflicts();

        RoomConflict arrival = only(found, RoomConflictKind.OVERSTAY_ARRIVAL);
        assertThat(arrival.getText()).isEqualTo(
                "Room " + type.unit(0).getLabel() + ": Into Overdue arrives today, Overdue is still there (past check-out)");
        assertThat(arrival.getBookingId()).isEqualTo(overdue.getId());
        RoomConflict moved = only(found, RoomConflictKind.MOVE_ROOM_OCCUPIED);
        assertThat(moved.getText()).isEqualTo(
                "Room " + type.unit(2).getLabel() + ": Mover has moved in, Holder is still there (past check-out)");
        assertThat(moved.getBookingId()).isEqualTo(holder.getId());
        RoomConflict noRoom = only(found, RoomConflictKind.MOVE_WITHOUT_ROOM);
        assertThat(noRoom.getText()).isEqualTo(
                "Waiting is moving: the new room is not chosen yet (still in Room " + type.unit(4).getLabel() + ")");
        assertThat(noRoom.getBookingId()).isEqualTo(waiting.getId());
        RoomConflict without = only(found, RoomConflictKind.ARRIVAL_WITHOUT_ROOM);
        assertThat(without.getText()).isEqualTo("Roomless arrives today with no room assigned (" + type.room().getName() + ")");
        assertThat(without.getBookingId()).isEqualTo(roomless.getId());
        RoomConflict turnover = only(found, RoomConflictKind.ARRIVAL_AFTER_DEPARTURE);
        assertThat(turnover.getInformational()).isTrue();
        assertThat(turnover.getBookingId()).isEqualTo(leaving.getId());
        // The information comes last.
        assertThat(found.get(found.size() - 1)).isEqualTo(turnover);
        assertThat(found.stream().filter(RoomConflict::getInformational)).hasSize(1);
    }

    @Test
    void anArrivalIntoARoomAWaitingGuestIsStillIn_isListed() {
        Type type = type(1);
        Type other = type(1);
        Booking waiting = booking(type, 0, "Waiting", TODAY.minusDays(2), TODAY.plusDays(3));
        // Moved to another type from today with no room picked: this type has a room to sell, the room itself is not empty.
        waiting = bookingService.relocate(waiting.getId(), new RelocationInput(TODAY.toString(), other.id()));
        Booking arrival = booking(type, 0, "Arrives", TODAY, TODAY.plusDays(1));
        waiting = arrived(waiting);

        List<RoomConflict> found = conflicts();

        assertThat(found).extracting(RoomConflict::getKind)
                .containsExactly(RoomConflictKind.ARRIVAL_ROOM_OCCUPIED, RoomConflictKind.MOVE_WITHOUT_ROOM);
        assertThat(found.get(0).getText()).isEqualTo("Room " + type.unit(0).getLabel()
                + ": Arrives arrives today, Waiting is still there (new room not chosen yet)");
        assertThat(found.get(0).getBookingId()).isEqualTo(waiting.getId());
        assertThat(arrival.getId()).isNotEqualTo(waiting.getId());
    }

    /** The summary's figure and lines are the board's list without the turnover - and no guest's name goes with them. */
    @Test
    void theMorningSummarySaysWhatTodayShows() {
        Type type = type(2);
        Booking overdue = booking(type, 0, "Secretive Overdue", TODAY.minusDays(4), TODAY.minusDays(1));
        booking(type, 0, "Secretive Arrival", TODAY, TODAY.plusDays(2));
        unassigned(type, "Secretive Roomless", TODAY, TODAY.plusDays(2));
        arrived(overdue);
        long onToday = occupancyService.getTodayBoard().getRoomConflicts().stream().filter(c -> !c.getInformational()).count();
        StaffBotSettingsEntity settings = settingsService.getEntity();

        StaffSummaryService.Data data = summaryService.collect(settings);
        String text = summaryService.render(data, NotificationLanguage.EN);

        assertThat(data.conflicts()).hasSize((int) onToday);
        assertThat(text).contains("Room conflicts: " + onToday + ".")
                .contains("- " + type.unit(0).getLabel() + ": a guest past check-out, an arrival today")
                .contains("- " + type.room().getName() + ": an arrival with no room assigned")
                .doesNotContain("Secretive");

        settings.setSummaryRoomConflicts(false);
        assertThat(summaryService.render(summaryService.collect(settings), NotificationLanguage.EN)).doesNotContain("Room conflicts");
        settings.setSummaryRoomConflicts(true);
    }
}
