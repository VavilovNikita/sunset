package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.AuditLogEntity;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.model.BookingSegment;
import com.sunsetbeach.model.CheckOutInput;
import com.sunsetbeach.model.HousekeepingStatus;
import com.sunsetbeach.model.NightAuditBooking;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.RelocationQuote;
import com.sunsetbeach.model.RelocationUndoInput;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
import com.sunsetbeach.model.RoomUnitBlockInput;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.model.SwapSegmentRoomUnitInput;
import com.sunsetbeach.repository.AuditLogRepository;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.support.FixedHotelClockConfig;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.transaction.annotation.Transactional;

/**
 * Which nights a change of room moves. A guest in the house is never put into a room booked for tonight if they will
 * sleep in it tonight past their check-out; and the Room unit field never rewrites nights already slept while there are
 * nights left to move instead. "Today" is pinned to 2034-03-10.
 */
@SpringBootTest
@Import(FixedHotelClockConfig.class)
@Transactional
class RoomChangeNightsTests extends AbstractIntegrationTest {

    private static final LocalDate TODAY = LocalDate.parse("2034-03-10");

    @Autowired private BookingService bookingService;
    @Autowired private BookingOccupancyService occupancyService;
    @Autowired private NightAuditService nightAuditService;
    @Autowired private RoomUnitService roomUnitService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private final List<String> bookingIds = new ArrayList<>();

    @BeforeEach
    void signIn() {
        StaffPrincipal principal = new StaffPrincipal("cashier-actor", "room-nights-actor@example.com", Role.CASHIER);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of(new SimpleGrantedAuthority("ROLE_CASHIER"))));
    }

    /** Audit rows are written in their own transaction and survive the test's rollback. */
    @AfterTransaction
    void removeAuditEntries() {
        SecurityContextHolder.clearContext();
        auditLogRepository.deleteAll(auditLogRepository.findAll().stream().filter(e -> bookingIds.contains(e.getEntityId())).toList());
        bookingIds.clear();
    }

    private RoomEntity type() {
        RoomEntity r = new RoomEntity();
        r.setName("Room Nights " + UUID.randomUUID());
        r.setDescription("Used only by RoomChangeNightsTests");
        r.setCapacity(2);
        r.setBasePrice(new BigDecimal("1000.00"));
        return roomRepository.saveAndFlush(r);
    }

    private RoomUnitEntity unit(RoomEntity type) {
        RoomUnitEntity u = new RoomUnitEntity();
        u.setRoomId(type.getId());
        u.setLabel("RN-" + UUID.randomUUID().toString().substring(0, 8));
        u.setActive(true);
        u.setHousekeepingStatus(HousekeepingStatus.CLEAN);
        return roomUnitRepository.saveAndFlush(u);
    }

    private Booking booking(RoomUnitEntity unit, String guest, LocalDate checkIn, LocalDate checkOut) {
        Booking b = bookingService.createStaffBooking(new StaffBookingCreateInput(
                unit.getRoomId(), guest, checkIn.toString(), checkOut.toString(), BookingChannel.WALK_IN, 1));
        bookingIds.add(b.getId());
        return bookingService.assignRoomUnit(b.getId(), into(unit));
    }

    /** In the house since the arrival day. */
    private Booking arrived(Booking booking) {
        BookingEntity entity = bookingRepository.findById(booking.getId()).orElseThrow();
        entity.setOccupancyStatus(OccupancyStatus.CHECKED_IN);
        entity.setCheckedInAt(entity.getCheckIn().atTime(8, 0));
        bookingRepository.saveAndFlush(entity);
        return bookingService.getById(booking.getId());
    }

    private static RoomUnitAssignmentInput into(RoomUnitEntity unit) {
        return new RoomUnitAssignmentInput().roomUnitId(unit == null ? null : unit.getId());
    }

    private HousekeepingStatus housekeeping(RoomUnitEntity unit) {
        return roomUnitRepository.findById(unit.getId()).orElseThrow().getHousekeepingStatus();
    }

    private AuditLogEntity lastEntry(Booking booking) {
        return auditLogRepository.findAll().stream()
                .filter(e -> booking.getId().equals(e.getEntityId()))
                .max(Comparator.comparing(AuditLogEntity::getCreatedAt))
                .orElseThrow();
    }

    /** Each segment as "from..to label". */
    private static List<String> parts(Booking booking) {
        return booking.getSegments().stream()
                .map(s -> s.getCheckIn() + ".." + s.getCheckOut() + " " + label(s))
                .toList();
    }

    private static String label(BookingSegment segment) {
        return segment.getRoomUnit() == null ? "-" : segment.getRoomUnit().getLabel();
    }

    private static String part(LocalDate from, LocalDate to, RoomUnitEntity unit) {
        return from + ".." + to + " " + (unit == null ? "-" : unit.getLabel());
    }

    private static String sold(RoomUnitEntity unit, String guest) {
        return "Room " + unit.getLabel() + " is booked for tonight (10 Mar 2034) by " + guest + ". Choose another room.";
    }

    // ---- a guest past check-out sleeps in the room tonight -------------------------------------------------

    /** An overdue guest in one room; another of the type booked for tonight, a third free. */
    private record Overdue(RoomEntity type, RoomUnitEntity own, RoomUnitEntity sold, RoomUnitEntity free, Booking guest, Booking tonight) {}

    private Overdue overdue() {
        RoomEntity type = type();
        RoomUnitEntity own = unit(type);
        RoomUnitEntity taken = unit(type);
        RoomUnitEntity free = unit(type);
        Booking guest = arrived(booking(own, "Overdue", TODAY.minusDays(4), TODAY.minusDays(1)));
        Booking tonight = booking(taken, "Sold Tonight", TODAY, TODAY.plusDays(2));
        // A booking from tomorrow takes nothing tonight.
        booking(free, "Tomorrow", TODAY.plusDays(1), TODAY.plusDays(2));
        return new Overdue(type, own, taken, free, guest, tonight);
    }

    @Test
    void theRoomUnitField_doesNotPutAnOverdueGuestIntoARoomSoldForTonight() {
        Overdue o = overdue();

        assertThatThrownBy(() -> bookingService.assignRoomUnit(o.guest().getId(), into(o.sold())))
                .isInstanceOf(ConflictException.class)
                .hasMessage(sold(o.sold(), "Sold Tonight"));
        assertThatThrownBy(() -> bookingService.assignSegmentRoomUnit(
                        o.guest().getId(), o.guest().getSegments().get(0).getId(), into(o.sold())))
                .isInstanceOf(ConflictException.class)
                .hasMessage(sold(o.sold(), "Sold Tonight"));

        assertThat(bookingService.assignRoomUnit(o.guest().getId(), into(o.free())).getRoomUnitId().get()).isEqualTo(o.free().getId());
    }

    @Test
    void relocationAndAScheduleChange_refuseItToo_andTheirQuotesSayItFirst() {
        Overdue o = overdue();
        RelocationInput move = new RelocationInput(TODAY.minusDays(2).toString(), o.type().getId()).roomUnitId(o.sold().getId());

        RelocationQuote quote = bookingService.quoteRelocation(o.guest().getId(), move);
        assertThat(quote.getReason().get()).isEqualTo(sold(o.sold(), "Sold Tonight"));
        assertThatThrownBy(() -> bookingService.relocate(o.guest().getId(), move))
                .isInstanceOf(ConflictException.class)
                .hasMessage(sold(o.sold(), "Sold Tonight"));

        BookingScheduleInput roomOnly = new BookingScheduleInput(o.guest().getCheckIn(), o.guest().getCheckOut()).roomUnitId(o.sold().getId());
        BookingScheduleQuote schedule = bookingService.quoteSchedule(o.guest().getId(), roomOnly);
        assertThat(schedule.getReason().get()).isEqualTo(sold(o.sold(), "Sold Tonight"));
        assertThatThrownBy(() -> bookingService.updateSchedule(o.guest().getId(), roomOnly))
                .isInstanceOf(ConflictException.class)
                .hasMessage(sold(o.sold(), "Sold Tonight"));

        bookingService.relocate(o.guest().getId(),
                new RelocationInput(TODAY.minusDays(2).toString(), o.type().getId()).roomUnitId(o.free().getId()));
    }

    /** Swapping with the very booking that holds tonight leaves the room to the overdue guest; with another, it does not. */
    @Test
    void aSwap_isRefusedUnlessTonightsBookingIsTheOneLeavingTheRoom() {
        Overdue o = overdue();
        RoomUnitEntity other = unit(o.type());
        Booking nextWeek = booking(o.sold(), "Next Week", TODAY.plusDays(7), TODAY.plusDays(9));
        String own = o.guest().getSegments().get(0).getId();

        assertThatThrownBy(() -> bookingService.swapSegmentRoomUnit(
                        o.guest().getId(), own, new SwapSegmentRoomUnitInput(nextWeek.getSegments().get(0).getId())))
                .isInstanceOf(ConflictException.class)
                .hasMessage(sold(o.sold(), "Sold Tonight"));

        bookingService.swapSegmentRoomUnit(o.guest().getId(), own, new SwapSegmentRoomUnitInput(o.tonight().getSegments().get(0).getId()));

        assertThat(bookingService.getById(o.guest().getId()).getRoomUnitId().get()).isEqualTo(o.sold().getId());
        assertThat(bookingService.getById(o.tonight().getId()).getRoomUnitId().get()).isEqualTo(o.own().getId());
        assertThat(housekeeping(other)).isEqualTo(HousekeepingStatus.CLEAN);
    }

    @Test
    void aRoomBlockedTonight_isNotFreeEither() {
        Overdue o = overdue();
        RoomUnitEntity blocked = unit(o.type());
        roomUnitService.createBlock(blocked.getId(), new RoomUnitBlockInput(TODAY.toString(), TODAY.toString(), "Repair"), null);

        assertThatThrownBy(() -> bookingService.assignRoomUnit(o.guest().getId(), into(blocked)))
                .isInstanceOf(ConflictException.class)
                .hasMessageStartingWith("Room " + blocked.getLabel() + " is blocked (Repair)");
    }

    /** The departure day's night is free to sell, so a guest due out today may be moved into an arrival's room. */
    @Test
    void aGuestDueOutToday_mayBeMovedIntoARoomWithAnArrivalToday() {
        RoomEntity type = type();
        RoomUnitEntity own = unit(type);
        RoomUnitEntity arrivalRoom = unit(type);
        Booking leaving = arrived(booking(own, "Leaving", TODAY.minusDays(3), TODAY));
        booking(arrivalRoom, "Arrives Today", TODAY, TODAY.plusDays(2));

        Booking moved = bookingService.assignRoomUnit(leaving.getId(), into(arrivalRoom));

        assertThat(moved.getRoomUnitId().get()).isEqualTo(arrivalRoom.getId());
    }

    /** Clearing a relocated overdue guest's last room sends them back to the earlier one - not if that is sold tonight. */
    @Test
    void anOverdueGuestIsNotSentBackIntoARoomSoldForTonight() {
        RoomEntity type = type();
        RoomUnitEntity first = unit(type);
        RoomUnitEntity second = unit(type);
        Booking guest = booking(first, "Moved Once", TODAY.minusDays(4), TODAY.minusDays(1));
        guest = bookingService.relocate(guest.getId(),
                new RelocationInput(TODAY.minusDays(2).toString(), type.getId()).roomUnitId(second.getId()));
        guest = arrived(guest);
        booking(first, "Sold Tonight", TODAY, TODAY.plusDays(2));
        String id = guest.getId();
        String last = guest.getSegments().get(1).getId();

        assertThatThrownBy(() -> bookingService.undoRelocation(id, new RelocationUndoInput(TODAY.minusDays(2).toString())))
                .isInstanceOf(ConflictException.class)
                .hasMessage(sold(first, "Sold Tonight"));
        // Last: inside the test's transaction the refused write below stays visible.
        assertThatThrownBy(() -> bookingService.assignSegmentRoomUnit(id, last, into(null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Room " + first.getLabel() + " is booked for tonight (10 Mar 2034) by Sold Tonight."
                        + " Without a new room this guest would be back in it - choose another room instead.");
    }

    // ---- the Room unit field and nights already slept ------------------------------------------------------

    @Test
    void aStayUnderWayIsMovedFromToday_theEarlierNightsStayInTheOldRoom() {
        for (boolean bySegment : List.of(false, true)) {
            RoomEntity type = type();
            RoomUnitEntity old = unit(type);
            RoomUnitEntity next = unit(type);
            Booking guest = arrived(booking(old, "Under Way", TODAY.minusDays(2), TODAY.plusDays(3)));

            Booking moved = bySegment
                    ? bookingService.assignSegmentRoomUnit(guest.getId(), guest.getSegments().get(0).getId(), into(next))
                    : bookingService.assignRoomUnit(guest.getId(), into(next));

            assertThat(parts(moved)).containsExactly(part(TODAY.minusDays(2), TODAY, old), part(TODAY, TODAY.plusDays(3), next));
            assertThat(moved.getRoomUnitId().get()).isEqualTo(next.getId());
            assertThat(moved.getTotalPrice()).isEqualTo(guest.getTotalPrice());
            assertThat(moved.getRoomMoveNote()).isEqualTo("Moved from today; earlier nights stay in Room " + old.getLabel());
            assertThat(housekeeping(old)).isEqualTo(HousekeepingStatus.DIRTY);
            assertThat(housekeeping(next)).isEqualTo(HousekeepingStatus.CLEAN);
            assertThat(lastEntry(moved).getAction()).isEqualTo(AuditAction.BOOKING_RELOCATED);
            assertThat(lastEntry(moved).getSummary())
                    .contains("(" + old.getLabel() + ")", "(" + next.getLabel() + ")", "effective 10 Mar 2034", "original rate kept")
                    .endsWith("; " + old.getLabel() + " marked dirty");
            // Read again, the note is gone: it is about the change, not the booking.
            assertThat(bookingService.getById(guest.getId()).getRoomMoveNote()).isNull();
        }
    }

    /** Only today's part is split; a later part keeps its room. */
    @Test
    void ofARelocatedStay_onlyTodaysPartIsSplit() {
        RoomEntity type = type();
        RoomUnitEntity now = unit(type);
        RoomUnitEntity later = unit(type);
        RoomUnitEntity next = unit(type);
        Booking guest = booking(now, "Two Parts", TODAY.minusDays(2), TODAY.plusDays(4));
        guest = arrived(bookingService.relocate(guest.getId(),
                new RelocationInput(TODAY.plusDays(2).toString(), type.getId()).roomUnitId(later.getId())));

        Booking moved = bookingService.assignSegmentRoomUnit(guest.getId(), guest.getSegments().get(0).getId(), into(next));

        assertThat(parts(moved)).containsExactly(part(TODAY.minusDays(2), TODAY, now), part(TODAY, TODAY.plusDays(2), next),
                part(TODAY.plusDays(2), TODAY.plusDays(4), later));
        assertThat(moved.getRoomUnit().getId()).isEqualTo(later.getId());
    }

    /** What was slept in is not asked to be free: somebody else's earlier nights in the new room do not matter. */
    @Test
    void onlyTheNightsFromTodayHaveToBeFreeInTheNewRoom() {
        RoomEntity type = type();
        RoomUnitEntity old = unit(type);
        RoomUnitEntity next = unit(type);
        booking(next, "Before", TODAY.minusDays(2), TODAY);
        Booking guest = arrived(booking(old, "Under Way", TODAY.minusDays(2), TODAY.plusDays(3)));

        assertThat(bookingService.assignRoomUnit(guest.getId(), into(next)).getRoomUnitId().get()).isEqualTo(next.getId());
    }

    @Test
    void theNightAuditOfYesterday_showsTheOldRoomAfterTheMove() {
        RoomEntity type = type();
        RoomUnitEntity old = unit(type);
        RoomUnitEntity next = unit(type);
        Booking guest = arrived(booking(old, "Audited", TODAY.minusDays(2), TODAY.plusDays(3)));
        bookingService.assignRoomUnit(guest.getId(), into(next));
        // The night audit names a stay once something about it is open: here, an unpaid balance after check-out.
        occupancyService.checkOut(guest.getId(), new CheckOutInput());

        NightAuditBooking row = nightAuditService.get(TODAY.minusDays(1).toString()).getUnpaidBalances().stream()
                .filter(r -> r.getId().equals(guest.getId()))
                .findFirst()
                .orElseThrow();

        assertThat(row.getRoomUnitLabel().orElse(null)).isEqualTo(old.getLabel());
    }

    @Test
    void aPartBeginningToday_andAGuestNotYetCheckedIn_haveTheWholePartChanged() {
        record Case(LocalDate checkIn, boolean inHouse) {}
        for (Case c : List.of(new Case(TODAY, true), new Case(TODAY.minusDays(1), false), new Case(TODAY.plusDays(2), false))) {
            RoomEntity type = type();
            RoomUnitEntity old = unit(type);
            RoomUnitEntity next = unit(type);
            Booking guest = booking(old, "Whole", c.checkIn(), TODAY.plusDays(5));
            if (c.inHouse()) {
                guest = arrived(guest);
            }

            Booking changed = bookingService.assignRoomUnit(guest.getId(), into(next));

            assertThat(parts(changed)).containsExactly(part(c.checkIn(), TODAY.plusDays(5), next));
            assertThat(changed.getRoomMoveNote()).isNull();
            assertThat(lastEntry(changed).getAction()).isEqualTo(AuditAction.BOOKING_ROOM_ASSIGNED);
            assertThat(lastEntry(changed).getSummary()).doesNotContain("earlier nights");
        }
    }

    /** No night from today on to split off: the part moves as before, and the history says its nights went along. */
    @Test
    void dueOutOrPastCheckOut_theWholeLastPartMoves_andTheHistorySaysTheEarlierNightsWentToo() {
        for (LocalDate checkOut : List.of(TODAY, TODAY.minusDays(1))) {
            RoomEntity type = type();
            RoomUnitEntity old = unit(type);
            RoomUnitEntity next = unit(type);
            Booking guest = arrived(booking(old, "Leaving", TODAY.minusDays(4), checkOut));

            Booking changed = bookingService.assignRoomUnit(guest.getId(), into(next));

            assertThat(parts(changed)).containsExactly(part(TODAY.minusDays(4), checkOut, next));
            assertThat(changed.getRoomMoveNote()).isNull();
            assertThat(lastEntry(changed).getAction()).isEqualTo(AuditAction.BOOKING_ROOM_ASSIGNED);
            assertThat(lastEntry(changed).getSummary()).endsWith("; the earlier nights (6 Mar 2034 to "
                    + com.sunsetbeach.mapper.DateText.date(checkOut) + ") are now recorded in room " + next.getLabel()
                    + "; " + old.getLabel() + " marked dirty");
        }
    }

    @Test
    void clearingTheRoomOfNightsAlreadySlept_isRefused() {
        RoomEntity type = type();
        RoomUnitEntity first = unit(type);
        RoomUnitEntity second = unit(type);
        Booking guest = booking(first, "Moved Yesterday", TODAY.minusDays(3), TODAY.plusDays(3));
        guest = arrived(bookingService.relocate(guest.getId(),
                new RelocationInput(TODAY.minusDays(1).toString(), type.getId()).roomUnitId(second.getId())));
        String id = guest.getId();
        String today = guest.getSegments().get(1).getId();

        assertThatThrownBy(() -> bookingService.assignSegmentRoomUnit(id, today, into(null)))
                .isInstanceOf(ValidationException.class);
        assertThat(parts(bookingService.getById(id))).endsWith(part(TODAY.minusDays(1), TODAY.plusDays(3), second));
    }

    /** A move that took effect yesterday with no room: picking it now starts today, the guest having stayed put. */
    @Test
    void pickingTheRoomOfAMoveThatTookEffectEarlier_startsFromToday() {
        RoomEntity type = type();
        RoomUnitEntity old = unit(type);
        RoomEntity other = type();
        RoomUnitEntity next = unit(other);
        Booking guest = booking(old, "Waiting", TODAY.minusDays(3), TODAY.plusDays(3));
        guest = arrived(bookingService.relocate(guest.getId(), new RelocationInput(TODAY.minusDays(1).toString(), other.getId())));

        Booking moved = bookingService.assignSegmentRoomUnit(guest.getId(), guest.getSegments().get(1).getId(), into(next));

        // The nights since the move were slept in the old room, and are recorded there.
        assertThat(parts(moved)).containsExactly(part(TODAY.minusDays(3), TODAY.minusDays(1), old),
                part(TODAY.minusDays(1), TODAY, old), part(TODAY, TODAY.plusDays(3), next));
        assertThat(moved.getRoomMoveNote()).isEqualTo("Moved from today; earlier nights stay in Room " + old.getLabel());
        assertThat(moved.getPendingRoomMove()).isNull();
        assertThat(housekeeping(old)).isEqualTo(HousekeepingStatus.DIRTY);
    }

    /** Recording a waiting guest in the room they are actually in rewrites nothing, so nothing is split. */
    @Test
    void pickingTheRoomAWaitingGuestIsAlreadyIn_fillsThePart() {
        RoomEntity type = type();
        RoomUnitEntity old = unit(type);
        Booking guest = booking(old, "Stays Put", TODAY.minusDays(3), TODAY.plusDays(3));
        guest = arrived(bookingService.relocate(guest.getId(), new RelocationInput(TODAY.minusDays(1).toString(), type.getId())));

        Booking filled = bookingService.assignSegmentRoomUnit(guest.getId(), guest.getSegments().get(1).getId(), into(old));

        assertThat(parts(filled)).containsExactly(part(TODAY.minusDays(3), TODAY.minusDays(1), old),
                part(TODAY.minusDays(1), TODAY.plusDays(3), old));
        assertThat(filled.getRoomMoveNote()).isNull();
        assertThat(housekeeping(old)).isEqualTo(HousekeepingStatus.CLEAN);
    }
}
