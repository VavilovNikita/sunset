package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.ForbiddenException;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.model.CalendarBooking;
import com.sunsetbeach.model.CheckOutInput;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.RelocationQuote;
import com.sunsetbeach.model.RepriceInput;
import com.sunsetbeach.model.SwapSegmentRoomUnitInput;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Moving an arrival to a date before today is a manager's, as back-entry at creation is; and the room of a stay that is
 * over is not changed by any of the ordinary writes. "Today" is 2034-03-10.
 */
class BackEntryAndDepartedRoomTests extends RoomScenarioTestBase {

    private static final String MANAGER_ONLY = "Only a manager can move the arrival to a date in the past";
    private static final String DEPARTED = "This guest has already checked out - the stay and its price can't be changed any more.";

    @Autowired private BookingCalendarService calendarService;
    @Autowired private EntityManager entityManager;

    @Test
    void movingAnArrivalToAPastDate_isAManagers() {
        Type type = type(1);
        Booking future = booking(type, 0, "Future", TODAY.plusDays(2), TODAY.plusDays(4));
        BookingScheduleInput back = dates(type, TODAY.minusDays(1), TODAY.plusDays(4));

        assertThatThrownBy(() -> bookingService.quoteSchedule(future.getId(), back, false))
                .isInstanceOf(ForbiddenException.class).hasMessage(MANAGER_ONLY);
        assertThatThrownBy(() -> bookingService.updateSchedule(future.getId(), back, false, false))
                .isInstanceOf(ForbiddenException.class).hasMessage(MANAGER_ONLY);

        // Today is nobody's back-entry.
        bookingService.updateSchedule(future.getId(), dates(type, TODAY, TODAY.plusDays(4)), false, false);
        assertThat(bookingService.updateSchedule(future.getId(), back, false, true).getCheckIn()).isEqualTo(TODAY.minusDays(1).toString());
    }

    @Test
    void aStayAlreadyUnderWay_isStillExtendedByACashier_andItsStartMovedBackByAManagerOnly() {
        Type type = type(1);
        Booking guest = arrived(booking(type, 0, "Stays", TODAY.minusDays(2), TODAY.plusDays(2)));

        Booking longer = bookingService.updateSchedule(
                guest.getId(), dates(type, TODAY.minusDays(2), TODAY.plusDays(3)), false, false);

        assertThat(longer.getCheckOut()).isEqualTo(TODAY.plusDays(3).toString());
        assertThatThrownBy(() -> bookingService.updateSchedule(
                        guest.getId(), dates(type, TODAY.minusDays(3), TODAY.plusDays(3)), false, false))
                .isInstanceOf(ForbiddenException.class).hasMessage(MANAGER_ONLY);
        // Cutting stayed nights off is nobody's: the same answer for a cashier as for a manager.
        assertThatThrownBy(() -> bookingService.updateSchedule(
                        guest.getId(), dates(type, TODAY.minusDays(1), TODAY.plusDays(3)), false, false))
                .isInstanceOf(ConflictException.class).hasMessageStartingWith("These nights have been stayed");
    }

    @Test
    void theRoomOfADepartedGuest_isNotChangedByTheFieldASegmentOrASwap() {
        Type type = type(3);
        Booking gone = arrived(booking(type, 0, "Gone", TODAY.minusDays(2), TODAY));
        occupancyService.checkOut(gone.getId(), new CheckOutInput());
        Booking other = booking(type, 1, "Next", TODAY, TODAY.plusDays(2));
        String id = gone.getId();

        assertThatThrownBy(() -> bookingService.assignRoomUnit(id, into(type.unit(2))))
                .isInstanceOf(ConflictException.class).hasMessage(DEPARTED);
        assertThatThrownBy(() -> bookingService.assignRoomUnit(id, into(null)))
                .isInstanceOf(ConflictException.class).hasMessage(DEPARTED);
        assertThatThrownBy(() -> bookingService.assignSegmentRoomUnit(id, segment(gone, 0), into(type.unit(2))))
                .isInstanceOf(ConflictException.class).hasMessage(DEPARTED);
        assertThatThrownBy(() -> bookingService.swapSegmentRoomUnit(
                        id, segment(gone, 0), new SwapSegmentRoomUnitInput(segment(other, 0))))
                .isInstanceOf(ConflictException.class).hasMessage(DEPARTED);
        assertThatThrownBy(() -> bookingService.swapSegmentRoomUnit(
                        other.getId(), segment(other, 0), new SwapSegmentRoomUnitInput(segment(gone, 0))))
                .isInstanceOf(ConflictException.class).hasMessage(DEPARTED);

        assertThat(parts(read(gone))).containsExactly(part(TODAY.minusDays(2), TODAY, type.unit(0)));
        assertThat(parts(read(other))).containsExactly(part(TODAY, TODAY.plusDays(2), type.unit(1)));
        // The calendar reads each segment's booking: segments saved in this transaction have to be loaded afresh for that.
        entityManager.flush();
        entityManager.clear();
        assertThat(calendarService.getCalendar(TODAY.minusDays(3), TODAY.plusDays(3)).getBookings())
                .filteredOn(b -> b.getBookingId().equals(id) || b.getBookingId().equals(other.getId()))
                .extracting(CalendarBooking::getBookingId, CalendarBooking::getCheckedOut)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(id, true), org.assertj.core.groups.Tuple.tuple(other.getId(), null));
    }

    /** A preview says the same "no" as the button behind it - it used to answer "available" for a stay that is over. */
    @Test
    void theQuotes_refuseADepartedGuest_likeTheChangesThemselves() {
        Type type = type(3);
        Booking gone = arrived(booking(type, 0, "Gone", TODAY.minusDays(2), TODAY));
        occupancyService.checkOut(gone.getId(), new CheckOutInput());
        String id = gone.getId();

        BookingScheduleInput longer = dates(type, TODAY.minusDays(2), TODAY.plusDays(1));
        BookingScheduleQuote schedule = bookingService.quoteSchedule(id, longer);
        assertThat(schedule.getAvailable()).isFalse();
        assertThat(schedule.getReason().get()).isEqualTo(DEPARTED);
        assertThatThrownBy(() -> bookingService.updateSchedule(id, longer)).isInstanceOf(ConflictException.class).hasMessage(DEPARTED);

        RelocationInput move = new RelocationInput(TODAY.minusDays(1).toString(), type.room().getId()).roomUnitId(type.unit(1).getId());
        RelocationQuote relocation = bookingService.quoteRelocation(id, move);
        assertThat(relocation.getAvailable()).isFalse();
        assertThat(relocation.getReason().get()).isEqualTo(DEPARTED);
        assertThatThrownBy(() -> bookingService.relocate(id, move)).isInstanceOf(ConflictException.class).hasMessage(DEPARTED);

        RepriceInput reprice = new RepriceInput(segment(gone, 0));
        assertThatThrownBy(() -> bookingService.quoteReprice(id, reprice)).isInstanceOf(ConflictException.class).hasMessage(DEPARTED);
    }

    private static BookingScheduleInput dates(Type type, LocalDate from, LocalDate to) {
        return new BookingScheduleInput(from.toString(), to.toString()).roomUnitId(type.unit(0).getId());
    }
}
