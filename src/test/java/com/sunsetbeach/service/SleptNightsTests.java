package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.ForbiddenException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.CheckOutInput;
import com.sunsetbeach.model.HousekeepingStatus;
import com.sunsetbeach.model.NightAuditBooking;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.RelocationUndoInput;
import com.sunsetbeach.model.SwapSegmentRoomUnitInput;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * A night already slept stays in the room it was slept in, whichever ordinary way the room is changed: a swap, a change
 * of dates with a room, the Room unit field of a late arrival or of a waiting guest; a past move is undone by a manager
 * only; and a guest past check-out is not relocated into a type that has no room for tonight. "Today" is 2034-03-10.
 */
class SleptNightsTests extends RoomScenarioTestBase {

    @Autowired private NightAuditService nightAuditService;

    // ---- a swap -------------------------------------------------------------------------------------------

    @Test
    void aSwapOfTwoStaysUnderWay_splitsBothAtToday() {
        Type type = type(2);
        Booking ann = arrived(booking(type, 0, "Ann", TODAY.minusDays(2), TODAY.plusDays(3)));
        Booking ben = arrived(booking(type, 1, "Ben", TODAY.minusDays(1), TODAY.plusDays(2)));

        Booking swapped = bookingService.swapSegmentRoomUnit(ann.getId(), segment(ann, 0), new SwapSegmentRoomUnitInput(segment(ben, 0)));

        assertThat(parts(swapped)).containsExactly(part(TODAY.minusDays(2), TODAY, type.unit(0)), part(TODAY, TODAY.plusDays(3), type.unit(1)));
        assertThat(parts(read(ben))).containsExactly(part(TODAY.minusDays(1), TODAY, type.unit(1)), part(TODAY, TODAY.plusDays(2), type.unit(0)));
        assertThat(swapped.getTotalPrice()).isEqualTo(ann.getTotalPrice());
        assertThat(read(ben).getTotalPrice()).isEqualTo(ben.getTotalPrice());
        assertThat(swapped.getRoomMoveNote()).isEqualTo("Moved from today; earlier nights stay in Room " + type.unit(0).getLabel()
                + ". Ben: Moved from today; earlier nights stay in Room " + type.unit(1).getLabel());
        assertThat(lastEntry(ann).getSummary()).contains("; moved from today, earlier nights stay in room " + type.unit(0).getLabel());
        assertThat(lastEntry(ben).getSummary()).contains("; moved from today, earlier nights stay in room " + type.unit(1).getLabel());
    }

    /**
     * The one due out today has no night left to split off: their part moves whole, and the history says what went along -
     * here beside a guest who came today, so nobody else slept in that room on those nights.
     */
    @Test
    void aSwapWithAGuestDueOut_movesThatPartWhole_andSaysSo() {
        Type type = type(2);
        Booking stays = booking(type, 0, "Came Today", TODAY, TODAY.plusDays(3));
        occupancyService.checkIn(stays.getId());
        Booking leaves = arrived(booking(type, 1, "Leaves", TODAY.minusDays(3), TODAY));

        Booking swapped = bookingService.swapSegmentRoomUnit(
                stays.getId(), segment(stays, 0), new SwapSegmentRoomUnitInput(segment(leaves, 0)));

        assertThat(parts(swapped)).containsExactly(part(TODAY, TODAY.plusDays(3), type.unit(1)));
        assertThat(parts(read(leaves))).containsExactly(part(TODAY.minusDays(3), TODAY, type.unit(0)));
        assertThat(lastEntry(leaves).getSummary()).contains("; the earlier nights (" + DateText.date(TODAY.minusDays(3)) + " to "
                + DateText.date(TODAY) + ") are now recorded in room " + type.unit(0).getLabel());
    }

    @Test
    void aFinishedPart_isNotChangedByAnyOrdinaryWay() {
        Type type = type(4);
        Booking booking = booking(type, 0, "Moved", TODAY.minusDays(4), TODAY.plusDays(2));
        Booking moved = arrived(bookingService.relocate(booking.getId(),
                new RelocationInput(TODAY.minusDays(1).toString(), type.id()).roomUnitId(type.unit(1).getId())));
        Booking other = booking(type, 2, "Other", TODAY.plusDays(1), TODAY.plusDays(2));
        String finished = segment(moved, 0);
        String passed = "These nights have passed; use Relocate from a past date (manager)";

        assertThatThrownBy(() -> bookingService.assignSegmentRoomUnit(moved.getId(), finished, into(type.unit(3))))
                .isInstanceOf(BadRequestException.class).hasMessage(passed);
        assertThatThrownBy(() -> bookingService.assignSegmentRoomUnit(moved.getId(), finished, into(null)))
                .isInstanceOf(BadRequestException.class).hasMessage(passed);
        assertThatThrownBy(() -> bookingService.swapSegmentRoomUnit(
                        other.getId(), segment(other, 0), new SwapSegmentRoomUnitInput(finished)))
                .isInstanceOf(BadRequestException.class).hasMessage(passed);
        // The same room again changes nothing, so nothing refuses it.
        assertThat(parts(bookingService.assignSegmentRoomUnit(moved.getId(), finished, into(type.unit(0))))).isEqualTo(parts(moved));
    }

    // ---- dates and a room together ------------------------------------------------------------------------

    @Test
    void anExtensionWithAnotherRoom_keepsTheSleptNights_andStartsTheNewRoomToday() {
        Type type = type(2);
        // Somebody else slept in the new room earlier this week: only the nights from today have to be free.
        booking(type, 1, "Before", TODAY.minusDays(2), TODAY);
        Booking guest = arrived(booking(type, 0, "Dragged", TODAY.minusDays(2), TODAY.plusDays(2)));
        BookingScheduleInput input =
                new BookingScheduleInput(guest.getCheckIn(), TODAY.plusDays(4).toString()).roomUnitId(type.unit(1).getId());

        assertThat(bookingService.quoteSchedule(guest.getId(), input).getAvailable()).isTrue();
        Booking changed = bookingService.updateSchedule(guest.getId(), input);

        assertThat(parts(changed)).containsExactly(part(TODAY.minusDays(2), TODAY, type.unit(0)), part(TODAY, TODAY.plusDays(4), type.unit(1)));
        assertThat(changed.getTotalPrice()).isEqualTo("6000.00");
        assertThat(changed.getRoomMoveNote()).isEqualTo("Moved from today; earlier nights stay in Room " + type.unit(0).getLabel());
        assertThat(housekeeping(type.unit(0))).isEqualTo(HousekeepingStatus.DIRTY);
        assertThat(lastEntry(guest).getSummary()).contains("; room " + type.unit(1).getLabel() + " from today, earlier nights stay in room "
                + type.unit(0).getLabel());
    }

    /** A bar dragged a day later onto another row would take last night off the stay altogether. */
    @Test
    void anotherRoomWithALaterArrivalDate_isRefused_whileThereAreSleptNights() {
        Type type = type(2);
        Booking guest = arrived(booking(type, 0, "Dragged", TODAY.minusDays(1), TODAY.plusDays(2)));
        BookingScheduleInput input =
                new BookingScheduleInput(TODAY.toString(), TODAY.plusDays(3).toString()).roomUnitId(type.unit(1).getId());
        String sentence =
                "These nights have been stayed and stay on the booking. To shorten the stay, change the departure or check out early.";

        assertThat(bookingService.quoteSchedule(guest.getId(), input).getReason().get()).isEqualTo(sentence);
        assertThatThrownBy(() -> bookingService.updateSchedule(guest.getId(), input))
                .isInstanceOf(ConflictException.class).hasMessage(sentence);
        assertThat(parts(read(guest))).containsExactly(part(TODAY.minusDays(1), TODAY.plusDays(2), type.unit(0)));
    }

    @Test
    void clearingTheRoomInADatesChange_isRefusedWhileThereAreSleptNights() {
        Type type = type(1);
        Booking guest = arrived(booking(type, 0, "Stays", TODAY.minusDays(1), TODAY.plusDays(2)));
        BookingScheduleInput input = new BookingScheduleInput(guest.getCheckIn(), TODAY.plusDays(3).toString()).roomUnitId(null);

        assertThat(bookingService.quoteSchedule(guest.getId(), input).getReason().get()).isEqualTo("A checked-in guest needs a room");
        assertThatThrownBy(() -> bookingService.updateSchedule(guest.getId(), input)).isInstanceOf(ValidationException.class);
    }

    /** Past check-out and not extending beyond today: nothing to split, so the history has to name the nights. */
    @Test
    void aRoomChangedWithTheDates_forAGuestPastCheckOut_saysWhichNightsWentAlong() {
        Type type = type(2);
        Booking guest = arrived(booking(type, 0, "Late", TODAY.minusDays(4), TODAY.minusDays(1)));
        BookingScheduleInput input = new BookingScheduleInput(guest.getCheckIn(), TODAY.toString()).roomUnitId(type.unit(1).getId());

        Booking changed = bookingService.updateSchedule(guest.getId(), input);

        assertThat(parts(changed)).containsExactly(part(TODAY.minusDays(4), TODAY, type.unit(1)));
        assertThat(changed.getRoomMoveNote()).isNull();
        assertThat(lastEntry(guest).getSummary()).contains("; the earlier nights (" + DateText.date(TODAY.minusDays(4)) + " to "
                + DateText.date(TODAY) + ") are now recorded in room " + type.unit(1).getLabel());
    }

    // ---- a late arrival -----------------------------------------------------------------------------------

    @Test
    void aGuestWhoCheckedInToday_hasTheWholePartChanged() {
        Type type = type(2);
        Booking guest = booking(type, 0, "Late Arrival", TODAY.minusDays(1), TODAY.plusDays(2));
        occupancyService.checkIn(guest.getId());

        Booking changed = bookingService.assignRoomUnit(guest.getId(), into(type.unit(1)));

        assertThat(parts(changed)).containsExactly(part(TODAY.minusDays(1), TODAY.plusDays(2), type.unit(1)));
        assertThat(changed.getRoomMoveNote()).isNull();
    }

    /** Somebody else slept in the new room the night before they came: that night stays where it was booked. */
    @Test
    void aLateArrivalMovedIntoARoomSleptInLastNight_keepsTheEarlierNightWhereItWas() {
        Type type = type(2);
        booking(type, 1, "Last Night", TODAY.minusDays(1), TODAY);
        Booking guest = booking(type, 0, "Late Arrival", TODAY.minusDays(1), TODAY.plusDays(2));
        occupancyService.checkIn(guest.getId());

        Booking changed = bookingService.assignRoomUnit(guest.getId(), into(type.unit(1)));

        assertThat(parts(changed)).containsExactly(
                part(TODAY.minusDays(1), TODAY, type.unit(0)), part(TODAY, TODAY.plusDays(2), type.unit(1)));
    }

    // ---- a guest who waited for a room --------------------------------------------------------------------

    @Test
    void afterTheRoomIsPicked_theNightAuditOfYesterdayShowsWhereTheWaitingGuestSlept() {
        Type old = type(1);
        Type other = type(1);
        Booking guest = booking(old, 0, "Waited", TODAY.minusDays(3), TODAY.plusDays(3));
        guest = arrived(bookingService.relocate(guest.getId(), new RelocationInput(TODAY.minusDays(2).toString(), other.id())));
        String total = guest.getTotalPrice();

        Booking picked = bookingService.assignSegmentRoomUnit(guest.getId(), segment(guest, 1), into(other.unit(0)));

        assertThat(parts(picked)).containsExactly(part(TODAY.minusDays(3), TODAY.minusDays(2), old.unit(0)),
                part(TODAY.minusDays(2), TODAY, old.unit(0)), part(TODAY, TODAY.plusDays(3), other.unit(0)));
        // The nights keep the price they had.
        assertThat(picked.getTotalPrice()).isEqualTo(total);
        assertThat(lastEntry(picked).getSummary()).contains("; the nights from " + DateText.date(TODAY.minusDays(2)) + " to "
                + DateText.date(TODAY) + " are recorded in room " + old.unit(0).getLabel() + ", where they were slept");
        // The night audit names a stay once something about it is open: here, an unpaid balance after check-out.
        occupancyService.checkOut(guest.getId(), new CheckOutInput());
        String id = guest.getId();
        NightAuditBooking row = nightAuditService.get(TODAY.minusDays(1).toString()).getUnpaidBalances().stream()
                .filter(r -> r.getId().equals(id))
                .findFirst()
                .orElseThrow();
        assertThat(row.getRoomUnitLabel().orElse(null)).isEqualTo(old.unit(0).getLabel());
    }

    // ---- undoing a past move ------------------------------------------------------------------------------

    @Test
    void onlyAManagerUndoesAMoveFromAPastDate() {
        Type type = type(3);
        Booking guest = booking(type, 0, "Moved", TODAY.minusDays(3), TODAY.plusDays(3));
        guest = arrived(bookingService.relocate(guest.getId(),
                new RelocationInput(TODAY.minusDays(1).toString(), type.id()).roomUnitId(type.unit(1).getId())));
        String id = guest.getId();
        RelocationUndoInput past = new RelocationUndoInput(TODAY.minusDays(1).toString());

        assertThatThrownBy(() -> bookingService.undoRelocation(id, past, false))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Only a manager can undo a move from a date in the past");
        assertThat(parts(bookingService.undoRelocation(id, past, true)))
                .containsExactly(part(TODAY.minusDays(3), TODAY.plusDays(3), type.unit(0)));
        // A move made from today is anybody's to take back.
        Booking again = bookingService.assignRoomUnit(id, into(type.unit(2)));
        assertThat(parts(bookingService.undoRelocation(again.getId(), new RelocationUndoInput(TODAY.toString()), false))).hasSize(1);
    }

    // ---- another type, and tonight ------------------------------------------------------------------------

    @Test
    void aGuestPastCheckOut_isNotRelocatedIntoATypeWithNoRoomForTonight() {
        Type own = type(1);
        Type full = type(2);
        Booking guest = arrived(booking(own, 0, "Overdue", TODAY.minusDays(4), TODAY.minusDays(1)));
        booking(full, 0, "Tonight", TODAY, TODAY.plusDays(2));
        // The second room is free as a room, but the type's other night-holder has none: the count is what says no.
        unassigned(full, "Roomless Tonight", TODAY, TODAY.plusDays(1));
        RelocationInput move = new RelocationInput(TODAY.minusDays(2).toString(), full.id()).roomUnitId(full.unit(1).getId());
        String sentence = full.room().getName() + " has no free room for tonight (" + DateText.date(TODAY)
                + "), and this guest, past check-out, would be sleeping in one.";

        assertThat(bookingService.quoteRelocation(guest.getId(), move).getReason().get()).isEqualTo(sentence);
        assertThatThrownBy(() -> bookingService.relocate(guest.getId(), move)).isInstanceOf(ConflictException.class).hasMessage(sentence);

        Type free = type(1);
        bookingService.relocate(guest.getId(),
                new RelocationInput(TODAY.minusDays(2).toString(), free.id()).roomUnitId(free.unit(0).getId()));
    }
}
