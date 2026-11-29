package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.model.CheckOutInput;
import com.sunsetbeach.model.NightAuditBooking;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.SwapSegmentRoomUnitInput;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * What stays on a booking and where: stayed nights are not cut off its start, a check-in after midnight has slept the
 * night before, a guest leaving without picking their new room has the nights recorded where they were, and a guest
 * with no night ahead is not moved into a room somebody else slept in. "Today" is 2034-03-10.
 */
class StayedNightsTests extends RoomScenarioTestBase {

    private static final String STAYED =
            "These nights have been stayed and stay on the booking. To shorten the stay, change the departure or check out early.";
    private static final String EXTEND_FIRST = "Extend the stay first, then move from today.";
    private static final String CHECK_OUT_OR_EXTEND = "Check out, or extend and move from today.";

    @Autowired private NightAuditService nightAuditService;

    // ---- the arrival date of a guest in the house ---------------------------------------------------------

    @Test
    void theArrivalOfAGuestInTheHouse_isNotMovedPastTheDayTheyCame() {
        Type type = type(2);
        Booking guest = arrived(booking(type, 0, "Stays", TODAY.minusDays(2), TODAY.plusDays(2)));
        // The same room (the dates form), and a bar dragged a day later on the calendar, onto its own row or another.
        for (BookingScheduleInput input : new BookingScheduleInput[] {
            new BookingScheduleInput(TODAY.minusDays(1).toString(), TODAY.plusDays(2).toString()).roomUnitId(type.unit(0).getId()),
            new BookingScheduleInput(TODAY.minusDays(1).toString(), TODAY.plusDays(3).toString()).roomUnitId(type.unit(0).getId()),
            new BookingScheduleInput(TODAY.toString(), TODAY.plusDays(3).toString()).roomUnitId(type.unit(1).getId())
        }) {
            BookingScheduleQuote quote = bookingService.quoteSchedule(guest.getId(), input);
            assertThat(quote.getAvailable()).isFalse();
            assertThat(quote.getReason().get()).isEqualTo(STAYED);
            assertThatThrownBy(() -> bookingService.updateSchedule(guest.getId(), input))
                    .isInstanceOf(ConflictException.class).hasMessage(STAYED);
        }
        assertThat(parts(read(guest))).containsExactly(part(TODAY.minusDays(2), TODAY.plusDays(2), type.unit(0)));

        // Earlier, and the departure, change as before.
        Booking changed = bookingService.updateSchedule(guest.getId(),
                new BookingScheduleInput(TODAY.minusDays(3).toString(), TODAY.plusDays(1).toString()).roomUnitId(type.unit(0).getId()));
        assertThat(parts(changed)).containsExactly(part(TODAY.minusDays(3), TODAY.plusDays(1), type.unit(0)));
    }

    /** Nights nobody was here for can still come off the start. */
    @Test
    void aLateArrival_mayHaveTheStartMovedUpToTheDayTheyCame() {
        Type type = type(1);
        Booking guest = booking(type, 0, "Two Days Late", TODAY.minusDays(2), TODAY.plusDays(2));
        occupancyService.checkIn(guest.getId());

        Booking changed = bookingService.updateSchedule(guest.getId(),
                new BookingScheduleInput(TODAY.toString(), TODAY.plusDays(2).toString()).roomUnitId(type.unit(0).getId()));

        assertThat(parts(changed)).containsExactly(part(TODAY, TODAY.plusDays(2), type.unit(0)));
    }

    // ---- a check-in after midnight ------------------------------------------------------------------------

    @Test
    void aCheckInBeforeSixTheNextDay_hasSleptTheNightBefore_inThatRoom() {
        Type type = type(2);
        Booking guest = checkedInAt(booking(type, 0, "Night Flight", TODAY.minusDays(1), TODAY.plusDays(2)), TODAY, LocalTime.of(1, 30));

        assertThatThrownBy(() -> bookingService.updateSchedule(guest.getId(),
                        new BookingScheduleInput(TODAY.toString(), TODAY.plusDays(2).toString()).roomUnitId(type.unit(0).getId())))
                .isInstanceOf(ConflictException.class).hasMessage(STAYED);

        Booking changed = bookingService.assignRoomUnit(guest.getId(), into(type.unit(1)));

        assertThat(parts(changed)).containsExactly(
                part(TODAY.minusDays(1), TODAY, type.unit(0)), part(TODAY, TODAY.plusDays(2), type.unit(1)));
    }

    @Test
    void aCheckInInTheMorningTheNextDay_hasTheWholePartChanged() {
        Type type = type(2);
        Booking guest = checkedInAt(booking(type, 0, "Morning", TODAY.minusDays(1), TODAY.plusDays(2)), TODAY, LocalTime.of(9, 0));

        Booking changed = bookingService.assignRoomUnit(guest.getId(), into(type.unit(1)));

        assertThat(parts(changed)).containsExactly(part(TODAY.minusDays(1), TODAY.plusDays(2), type.unit(1)));
    }

    // ---- leaving without the new room picked ---------------------------------------------------------------

    @Test
    void aCheckOutWithoutTheNewRoomPicked_recordsTheNightsWhereTheyWereSlept() {
        Type old = type(1);
        Type other = type(1);
        Booking guest = booking(old, 0, "Never Picked", TODAY.minusDays(3), TODAY.plusDays(3));
        guest = arrived(bookingService.relocate(guest.getId(), new RelocationInput(TODAY.minusDays(2).toString(), other.id())));
        String total = guest.getTotalPrice();

        Booking out = occupancyService.checkOut(guest.getId(), new CheckOutInput()).getBooking();

        assertThat(parts(out)).containsExactly(part(TODAY.minusDays(3), TODAY.minusDays(2), old.unit(0)),
                part(TODAY.minusDays(2), TODAY, old.unit(0)), part(TODAY, TODAY.plusDays(3), null));
        assertThat(out.getTotalPrice()).isEqualTo(total);
        assertThat(lastEntry(out).getSummary()).contains("; the nights from " + DateText.date(TODAY.minusDays(2)) + " to "
                + DateText.date(TODAY) + " are recorded in room " + old.unit(0).getLabel() + ", where they were slept");
        assertThat(roomOnTheNightAudit(out, TODAY.minusDays(2))).isEqualTo(old.unit(0).getLabel());
        assertThat(roomOnTheNightAudit(out, TODAY.minusDays(1))).isEqualTo(old.unit(0).getLabel());
    }

    @Test
    void theSame_whenTheStayIsShortenedAtCheckOut_orAlreadyOver() {
        Type old = type(2);
        Type other = type(1);
        Booking shortened = booking(old, 0, "Shortened", TODAY.minusDays(3), TODAY.plusDays(3));
        shortened = arrived(bookingService.relocate(shortened.getId(), new RelocationInput(TODAY.minusDays(1).toString(), other.id())));
        Booking overdue = booking(old, 1, "Overdue", TODAY.minusDays(4), TODAY.minusDays(1));
        overdue = arrived(bookingService.relocate(overdue.getId(), new RelocationInput(TODAY.minusDays(2).toString(), other.id())));

        Booking left = occupancyService.checkOut(shortened.getId(), new CheckOutInput().shortenStay(true)).getBooking();
        Booking gone = occupancyService.checkOut(overdue.getId(), new CheckOutInput()).getBooking();

        assertThat(parts(left)).containsExactly(part(TODAY.minusDays(3), TODAY.minusDays(1), old.unit(0)),
                part(TODAY.minusDays(1), TODAY, old.unit(0)));
        assertThat(parts(gone)).containsExactly(part(TODAY.minusDays(4), TODAY.minusDays(2), old.unit(1)),
                part(TODAY.minusDays(2), TODAY.minusDays(1), old.unit(1)));
    }

    // ---- no night ahead -----------------------------------------------------------------------------------

    @Test
    void aGuestWithNoNightAhead_isNotMovedIntoARoomSleptInOnTheirNights_andIsToldTheWayOn() {
        Type type = type(3);
        arrived(booking(type, 1, "Neighbour", TODAY.minusDays(3), TODAY));
        occupancyService.checkOut(bookingIds.get(bookingIds.size() - 1), new CheckOutInput());
        Booking due = arrived(booking(type, 0, "Due", TODAY.minusDays(2), TODAY));
        Booking late = arrived(booking(type, 2, "Late", TODAY.minusDays(3), TODAY.minusDays(1)));

        assertThatThrownBy(() -> bookingService.assignRoomUnit(due.getId(), into(type.unit(1))))
                .isInstanceOf(ConflictException.class)
                .hasMessage(taken(type, 1, "Neighbour", "Due", CHECK_OUT_OR_EXTEND));
        BookingScheduleInput sameDates =
                new BookingScheduleInput(late.getCheckIn(), late.getCheckOut()).roomUnitId(type.unit(1).getId());
        assertThat(bookingService.quoteSchedule(late.getId(), sameDates).getReason().get())
                .isEqualTo(taken(type, 1, "Neighbour", "Late", EXTEND_FIRST));
        assertThatThrownBy(() -> bookingService.assignRoomUnit(late.getId(), into(type.unit(1))))
                .isInstanceOf(ConflictException.class)
                .hasMessage(taken(type, 1, "Neighbour", "Late", EXTEND_FIRST));
        assertThatThrownBy(() -> bookingService.relocate(late.getId(),
                        new RelocationInput(TODAY.minusDays(2).toString(), type.id()).roomUnitId(type.unit(1).getId())))
                .isInstanceOf(ConflictException.class)
                .hasMessage(taken(type, 1, "Neighbour", "Late", EXTEND_FIRST));
    }

    /** The night after a departure has no booking over it: who slept it there is still found. */
    @Test
    void aNightSomebodySleptPastTheirCheckOut_countsAsTheirs() {
        Type type = type(2);
        Booking stayedOn = arrived(booking(type, 1, "Stayed On", TODAY.minusDays(4), TODAY.minusDays(2)));
        occupancyService.checkOut(stayedOn.getId(), new CheckOutInput());
        Booking late = arrived(booking(type, 0, "Late", TODAY.minusDays(2), TODAY.minusDays(1)));

        assertThatThrownBy(() -> bookingService.assignRoomUnit(late.getId(), into(type.unit(1))))
                .isInstanceOf(ConflictException.class)
                .hasMessage(taken(type, 1, "Stayed On", "Late", EXTEND_FIRST));
    }

    @Test
    void aSwapNeverLeavesTwoGuestsOnOnePastNight() {
        Type type = type(2);
        Booking stays = arrived(booking(type, 0, "Stays", TODAY.minusDays(2), TODAY.plusDays(3)));
        Booking leaves = arrived(booking(type, 1, "Leaves", TODAY.minusDays(3), TODAY));

        assertThatThrownBy(() -> bookingService.swapSegmentRoomUnit(
                        stays.getId(), segment(stays, 0), new SwapSegmentRoomUnitInput(segment(leaves, 0))))
                .isInstanceOf(ConflictException.class)
                .hasMessage(taken(type, 0, "Stays", "Leaves", CHECK_OUT_OR_EXTEND));
        assertThatThrownBy(() -> bookingService.swapSegmentRoomUnit(
                        leaves.getId(), segment(leaves, 0), new SwapSegmentRoomUnitInput(segment(stays, 0))))
                .isInstanceOf(ConflictException.class)
                .hasMessage(taken(type, 0, "Stays", "Leaves", CHECK_OUT_OR_EXTEND));
        assertThat(parts(read(stays))).containsExactly(part(TODAY.minusDays(2), TODAY.plusDays(3), type.unit(0)));
        assertThat(parts(read(leaves))).containsExactly(part(TODAY.minusDays(3), TODAY, type.unit(1)));
    }

    @Test
    void twoGuestsPastCheckOutWhoSleptTheSameNights_areNotSwappedEither() {
        Type type = type(2);
        Booking one = arrived(booking(type, 0, "One", TODAY.minusDays(3), TODAY.minusDays(1)));
        Booking two = arrived(booking(type, 1, "Two", TODAY.minusDays(3), TODAY.minusDays(1)));

        assertThatThrownBy(() -> bookingService.swapSegmentRoomUnit(
                        one.getId(), segment(one, 0), new SwapSegmentRoomUnitInput(segment(two, 0))))
                .isInstanceOf(ConflictException.class)
                .hasMessage(taken(type, 1, "Two", "One", EXTEND_FIRST));
    }

    private static String taken(Type type, int unit, String holder, String mover, String wayOn) {
        return "Room " + type.unit(unit).getLabel() + " is taken by " + holder + " on nights " + mover + " has already slept. " + wayOn;
    }

    /** Checked in at that hotel time. */
    private Booking checkedInAt(Booking booking, LocalDate day, LocalTime time) {
        BookingEntity entity = bookingRepository.findById(booking.getId()).orElseThrow();
        entity.setOccupancyStatus(OccupancyStatus.CHECKED_IN);
        entity.setCheckedInAt(day.atTime(time).atZone(ZoneId.of("Asia/Bangkok")).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime());
        bookingRepository.saveAndFlush(entity);
        return read(booking);
    }

    /** The night audit names a stay once something about it is open: here, an unpaid balance after check-out. */
    private String roomOnTheNightAudit(Booking booking, LocalDate date) {
        return nightAuditService.get(date.toString()).getUnpaidBalances().stream()
                .filter(r -> r.getId().equals(booking.getId()))
                .map((NightAuditBooking r) -> r.getRoomUnitLabel().orElse(null))
                .findFirst()
                .orElseThrow();
    }
}
