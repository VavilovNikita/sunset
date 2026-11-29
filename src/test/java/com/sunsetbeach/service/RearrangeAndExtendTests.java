package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingExtensionBlocker;
import com.sunsetbeach.model.BookingExtensionBlockerAction;
import com.sunsetbeach.model.BookingRearrangeInput;
import com.sunsetbeach.model.BookingRearrangeStep;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.RoomUnitBlockInput;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * An extension into a room others have: the quote names all of them and says what can be done about each, and one write
 * moves those not yet arrived out of the way and extends. "Today" is 2034-03-10.
 */
class RearrangeAndExtendTests extends RoomScenarioTestBase {

    @Autowired private RoomUnitService roomUnitService;

    private static BookingScheduleInput longer(Booking booking, Type type, LocalDate checkOut) {
        return new BookingScheduleInput(booking.getCheckIn(), checkOut.toString()).roomUnitId(type.unit(0).getId());
    }

    private static BookingRearrangeInput asShown(BookingScheduleInput input, BookingScheduleQuote quote) {
        List<BookingRearrangeStep> steps = quote.getBlockers().stream()
                .map(b -> new BookingRearrangeStep(b.getSegmentId()).roomUnitId(b.getRoomUnitId()))
                .toList();
        return new BookingRearrangeInput(input.getCheckIn(), input.getCheckOut(), input.getRoomUnitId().get(), steps);
    }

    private static String taken(Type type, String holders) {
        return "Room " + type.unit(0).getLabel() + " is taken " + holders + ".";
    }

    @Test
    void oneBookingInTheWay_isMovedToAFreeRoomOfTheType_andTheStayExtended() {
        Type type = type(2);
        Booking guest = arrived(booking(type, 0, "Stays", TODAY.minusDays(1), TODAY.plusDays(1)));
        Booking next = booking(type, 0, "Next", TODAY.plusDays(2), TODAY.plusDays(4));
        BookingScheduleInput input = longer(guest, type, TODAY.plusDays(3));

        BookingScheduleQuote quote = bookingService.quoteSchedule(guest.getId(), input);

        assertThat(quote.getAvailable()).isFalse();
        assertThat(quote.getReason().get()).isEqualTo(taken(type, "from " + DateText.date(TODAY.plusDays(2)) + " by Next"));
        assertThat(quote.getCanRearrange()).isTrue();
        assertThat(quote.getRelocateFirst()).isNull();
        BookingExtensionBlocker blocker = quote.getBlockers().get(0);
        assertThat(blocker.getAction()).isEqualTo(BookingExtensionBlockerAction.MOVE);
        assertThat(blocker.getRoomUnitId()).isEqualTo(type.unit(1).getId());
        assertThat(blocker.getText()).isEqualTo("Move Next's booking to Room " + type.unit(1).getLabel());
        // The ordinary save still refuses: nothing moves unless the desk says so.
        assertThatThrownBy(() -> bookingService.updateSchedule(guest.getId(), input)).isInstanceOf(ConflictException.class);

        Booking extended = bookingService.rearrangeAndExtend(guest.getId(), asShown(input, quote), false);

        assertThat(extended.getCheckOut()).isEqualTo(TODAY.plusDays(3).toString());
        assertThat(read(next).getRoomUnitId().get()).isEqualTo(type.unit(1).getId());
        assertThat(lastEntry(next).getSummary()).startsWith(
                "Room changed to " + type.unit(1).getLabel() + " to extend Stays's stay (was " + type.unit(0).getLabel());
        assertThat(read(next).getTotalPrice()).isEqualTo(next.getTotalPrice());
    }

    /** One of the two fits into the free room for all its nights; the other would not, and is left without one. */
    @Test
    void twoInTheWay_oneIsMovedAndOneLeftWithoutARoom() {
        Type type = type(3);
        Booking guest = arrived(booking(type, 0, "Stays", TODAY.minusDays(1), TODAY.plusDays(1)));
        Booking first = booking(type, 0, "First", TODAY.plusDays(1), TODAY.plusDays(2));
        Booking second = booking(type, 0, "Second", TODAY.plusDays(2), TODAY.plusDays(6));
        // Each other room is free for First, and neither for all of Second's nights.
        booking(type, 1, "Elsewhere", TODAY.plusDays(4), TODAY.plusDays(5));
        roomUnitService.createBlock(type.unit(2).getId(),
                new RoomUnitBlockInput(TODAY.plusDays(5).toString(), TODAY.plusDays(5).toString(), "Paint"), null);
        BookingScheduleInput input = longer(guest, type, TODAY.plusDays(3));

        BookingScheduleQuote quote = bookingService.quoteSchedule(guest.getId(), input);

        assertThat(quote.getReason().get()).isEqualTo(taken(type, "from " + DateText.date(TODAY.plusDays(1)) + " by First and from "
                + DateText.date(TODAY.plusDays(2)) + " by Second"));
        assertThat(quote.getBlockers()).extracting(BookingExtensionBlocker::getText).containsExactly(
                "Move First's booking to Room " + type.unit(1).getLabel(), "Leave Second without a room for now");

        bookingService.rearrangeAndExtend(guest.getId(), asShown(input, quote), false);

        assertThat(read(first).getRoomUnitId().get()).isEqualTo(type.unit(1).getId());
        assertThat(read(second).getRoomUnit()).isNull();
        assertThat(lastEntry(second).getSummary()).startsWith("Room unassigned to extend Stays's stay");
        assertThat(read(guest).getCheckOut()).isEqualTo(TODAY.plusDays(3).toString());
    }

    @Test
    void aRoomSomebodyIsCheckedInto_isNotProposed() {
        Type type = type(2);
        Booking guest = arrived(booking(type, 0, "Stays", TODAY.minusDays(1), TODAY.plusDays(1)));
        booking(type, 0, "Next", TODAY.plusDays(2), TODAY.plusDays(3));
        arrived(booking(type, 1, "Leaves Today", TODAY.minusDays(2), TODAY));

        BookingScheduleQuote quote = bookingService.quoteSchedule(guest.getId(), longer(guest, type, TODAY.plusDays(3)));

        assertThat(quote.getBlockers()).extracting(BookingExtensionBlocker::getAction)
                .containsExactly(BookingExtensionBlockerAction.UNASSIGN);
    }

    @Test
    void withNoRoomLeftInTheType_theExtensionStaysRefused() {
        Type type = type(2);
        Booking guest = arrived(booking(type, 0, "Stays", TODAY.minusDays(1), TODAY.plusDays(1)));
        Booking next = booking(type, 0, "Next", TODAY.plusDays(2), TODAY.plusDays(3));
        booking(type, 1, "Other", TODAY.plusDays(2), TODAY.plusDays(3));
        BookingScheduleInput input = longer(guest, type, TODAY.plusDays(3));

        BookingScheduleQuote quote = bookingService.quoteSchedule(guest.getId(), input);

        assertThat(quote.getReason().get()).isEqualTo(taken(type, "from " + DateText.date(TODAY.plusDays(2)) + " by Next")
                + " Move this guest to another room first (Relocate), then extend.");
        assertThat(quote.getBlockers()).isEmpty();
        assertThat(quote.getCanRearrange()).isNull();
        BookingRearrangeInput forced = new BookingRearrangeInput(input.getCheckIn(), input.getCheckOut(), type.unit(0).getId(),
                List.of(new BookingRearrangeStep(segment(next, 0))));
        assertThatThrownBy(() -> bookingService.rearrangeAndExtend(guest.getId(), forced, false))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Relocate");
        assertThat(read(next).getRoomUnitId().get()).isEqualTo(type.unit(0).getId());
    }

    /** Another guest in the house is due to move into the room: named, never moved by the server. */
    @Test
    void aPlannedMoveOfAGuestInTheHouse_isOnlyPointedAt() {
        Type type = type(3);
        Booking guest = arrived(booking(type, 0, "Stays", TODAY.minusDays(1), TODAY.plusDays(1)));
        Booking mover = booking(type, 1, "Mover", TODAY.minusDays(1), TODAY.plusDays(4));
        mover = arrived(bookingService.relocate(mover.getId(),
                new RelocationInput(TODAY.plusDays(2).toString(), type.id()).roomUnitId(type.unit(0).getId())));
        BookingScheduleInput input = longer(guest, type, TODAY.plusDays(3));

        BookingScheduleQuote quote = bookingService.quoteSchedule(guest.getId(), input);

        assertThat(quote.getCanRearrange()).isNull();
        assertThat(quote.getRelocateFirst()).isTrue();
        BookingExtensionBlocker blocker = quote.getBlockers().get(0);
        assertThat(blocker.getAction()).isEqualTo(BookingExtensionBlockerAction.OPEN_BOOKING);
        assertThat(blocker.getBookingId()).isEqualTo(mover.getId());
        assertThat(blocker.getText()).isEqualTo("Mover is due to move into this room on " + DateText.date(TODAY.plusDays(2)));
        assertThatThrownBy(() -> bookingService.rearrangeAndExtend(guest.getId(), asShown(input, quote), false))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void aPlanThatIsNoLongerTheServers_changesNothing() {
        Type type = type(3);
        Booking guest = arrived(booking(type, 0, "Stays", TODAY.minusDays(1), TODAY.plusDays(1)));
        Booking next = booking(type, 0, "Next", TODAY.plusDays(2), TODAY.plusDays(4));
        BookingScheduleInput input = longer(guest, type, TODAY.plusDays(3));
        BookingRearrangeInput shown = asShown(input, bookingService.quoteSchedule(guest.getId(), input));
        // Somebody books the proposed room in the meantime.
        booking(type, 1, "Quicker", TODAY.plusDays(3), TODAY.plusDays(4));

        assertThatThrownBy(() -> bookingService.rearrangeAndExtend(guest.getId(), shown, false))
                .isInstanceOf(ConflictException.class)
                .hasMessage("The rooms have changed since this was shown - check the dates again.");
        assertThat(read(next).getRoomUnitId().get()).isEqualTo(type.unit(0).getId());
        assertThat(read(guest).getCheckOut()).isEqualTo(TODAY.plusDays(1).toString());
    }
}
