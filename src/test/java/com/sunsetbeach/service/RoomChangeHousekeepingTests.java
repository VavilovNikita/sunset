package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.AuditLogEntity;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.HousekeepingStatus;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.RelocationUndoInput;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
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
 * The room a checked-in guest leaves is marked dirty by every change of the room of the part of their stay they are in
 * today - the booking's Room unit field first of all - and the booking's history says so. "Today" is pinned to
 * 2034-03-10.
 */
@SpringBootTest
@Import(FixedHotelClockConfig.class)
@Transactional
class RoomChangeHousekeepingTests extends AbstractIntegrationTest {

    private static final LocalDate TODAY = LocalDate.parse("2034-03-10");

    @Autowired private BookingService bookingService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private final List<String> bookingIds = new ArrayList<>();

    @BeforeEach
    void signIn() {
        StaffPrincipal principal = new StaffPrincipal("cashier-actor", "room-change-actor@example.com", Role.CASHIER);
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
        r.setName("Room Change " + UUID.randomUUID());
        r.setDescription("Used only by RoomChangeHousekeepingTests");
        r.setCapacity(2);
        r.setBasePrice(new BigDecimal("1000.00"));
        return roomRepository.saveAndFlush(r);
    }

    private RoomUnitEntity unit(RoomEntity type) {
        RoomUnitEntity u = new RoomUnitEntity();
        u.setRoomId(type.getId());
        u.setLabel("RC-" + UUID.randomUUID().toString().substring(0, 8));
        u.setActive(true);
        u.setHousekeepingStatus(HousekeepingStatus.CLEAN);
        return roomUnitRepository.saveAndFlush(u);
    }

    private Booking booking(RoomUnitEntity unit, String guest, LocalDate checkIn, LocalDate checkOut) {
        Booking b = bookingService.createStaffBooking(new StaffBookingCreateInput(
                unit.getRoomId(), guest, checkIn.toString(), checkOut.toString(), BookingChannel.WALK_IN, 1));
        bookingIds.add(b.getId());
        return bookingService.assignRoomUnit(b.getId(), new RoomUnitAssignmentInput().roomUnitId(unit.getId()));
    }

    private Booking arrived(Booking booking) {
        BookingEntity entity = bookingRepository.findById(booking.getId()).orElseThrow();
        entity.setOccupancyStatus(OccupancyStatus.CHECKED_IN);
        entity.setCheckedInAt(entity.getCheckIn().atTime(8, 0));
        bookingRepository.saveAndFlush(entity);
        return booking;
    }

    private HousekeepingStatus housekeeping(RoomUnitEntity unit) {
        return roomUnitRepository.findById(unit.getId()).orElseThrow().getHousekeepingStatus();
    }

    /** The newest history entry of the booking. */
    private String history(Booking booking) {
        return auditLogRepository.findAll().stream()
                .filter(e -> booking.getId().equals(e.getEntityId()))
                .max(java.util.Comparator.comparing(AuditLogEntity::getCreatedAt))
                .orElseThrow()
                .getSummary();
    }

    private RoomUnitAssignmentInput into(RoomUnitEntity unit) {
        return new RoomUnitAssignmentInput().roomUnitId(unit.getId());
    }

    @Test
    void theRoomUnitFieldOfAGuestInTheHouse_marksTheRoomTheyLeftDirty_andTheHistorySaysSo() {
        RoomEntity type = type();
        RoomUnitEntity old = unit(type);
        RoomUnitEntity next = unit(type);
        Booking guest = arrived(booking(old, "In House", TODAY.minusDays(1), TODAY.plusDays(2)));

        bookingService.assignRoomUnit(guest.getId(), into(next));

        assertThat(housekeeping(old)).isEqualTo(HousekeepingStatus.DIRTY);
        assertThat(housekeeping(next)).isEqualTo(HousekeepingStatus.CLEAN);
        // Under way since yesterday, so the field moves them from today: the history says it as a relocation.
        assertThat(history(guest)).contains("(" + old.getLabel() + ")", "(" + next.getLabel() + ")").endsWith("; " + old.getLabel() + " marked dirty");
    }

    /** Due out today and past check-out are still in the house; a room already dirty is not marked again. */
    @Test
    void aDepartureDayOrOverdueGuest_isInTheHouseToo_andADirtyRoomIsNotMarkedAgain() {
        for (LocalDate checkOut : List.of(TODAY, TODAY.minusDays(1))) {
            RoomEntity type = type();
            RoomUnitEntity old = unit(type);
            Booking guest = arrived(booking(old, "Leaving", TODAY.minusDays(3), checkOut));

            bookingService.assignRoomUnit(guest.getId(), into(unit(type)));

            assertThat(housekeeping(old)).isEqualTo(HousekeepingStatus.DIRTY);
        }
        RoomEntity type = type();
        RoomUnitEntity old = unit(type);
        Booking guest = arrived(booking(old, "Already Dirty", TODAY, TODAY.plusDays(2)));
        old.setHousekeepingStatus(HousekeepingStatus.DIRTY);
        roomUnitRepository.saveAndFlush(old);

        bookingService.assignRoomUnit(guest.getId(), into(unit(type)));

        assertThat(history(guest)).doesNotContain("marked dirty");
    }

    @Test
    void aGuestStillExpected_leavesTheOldRoomAsItWas() {
        RoomEntity type = type();
        RoomUnitEntity old = unit(type);
        Booking guest = booking(old, "Expected", TODAY, TODAY.plusDays(2));

        bookingService.assignRoomUnit(guest.getId(), into(unit(type)));

        assertThat(housekeeping(old)).isEqualTo(HousekeepingStatus.CLEAN);
        assertThat(history(guest)).doesNotContain("marked dirty");
    }

    @Test
    void onlyTodaysPartCounts_notOneStillToCome() {
        RoomEntity type = type();
        RoomUnitEntity now = unit(type);
        RoomUnitEntity planned = unit(type);
        RoomUnitEntity instead = unit(type);
        Booking guest = arrived(booking(now, "Moves Later", TODAY.minusDays(1), TODAY.plusDays(4)));
        guest = bookingService.relocate(guest.getId(),
                new RelocationInput(TODAY.plusDays(2).toString(), type.getId()).roomUnitId(planned.getId()));

        bookingService.assignSegmentRoomUnit(guest.getId(), guest.getSegments().get(1).getId(), into(instead));

        assertThat(housekeeping(planned)).isEqualTo(HousekeepingStatus.CLEAN);
        assertThat(housekeeping(now)).isEqualTo(HousekeepingStatus.CLEAN);
        assertThat(history(guest)).doesNotContain("marked dirty");

        // The same call on the part they are in.
        bookingService.assignSegmentRoomUnit(guest.getId(), guest.getSegments().get(0).getId(), into(unit(type)));

        assertThat(housekeeping(now)).isEqualTo(HousekeepingStatus.DIRTY);
        assertThat(history(guest)).endsWith("; " + now.getLabel() + " marked dirty");
    }

    @Test
    void aScheduleChangeToAnotherRoom_marksTheOldOne_butADateChangeAloneDoesNot() {
        RoomEntity type = type();
        RoomUnitEntity old = unit(type);
        RoomUnitEntity next = unit(type);
        Booking guest = arrived(booking(old, "Dragged", TODAY.minusDays(1), TODAY.plusDays(2)));

        bookingService.updateSchedule(guest.getId(),
                new BookingScheduleInput(TODAY.minusDays(1).toString(), TODAY.plusDays(3).toString()).roomUnitId(old.getId()));
        assertThat(housekeeping(old)).isEqualTo(HousekeepingStatus.CLEAN);

        bookingService.updateSchedule(guest.getId(),
                new BookingScheduleInput(TODAY.minusDays(1).toString(), TODAY.plusDays(3).toString()).roomUnitId(next.getId()));
        assertThat(housekeeping(old)).isEqualTo(HousekeepingStatus.DIRTY);
        assertThat(history(guest)).endsWith("; " + old.getLabel() + " marked dirty");
    }

    /** The guest in the house leaves their room to somebody still to arrive: that room has been slept in. */
    @Test
    void aSwap_marksTheRoomOfWhoeverIsInTheHouse_notOfAGuestStillExpected() {
        RoomEntity type = type();
        RoomUnitEntity lived = unit(type);
        RoomUnitEntity empty = unit(type);
        Booking inHouse = arrived(booking(lived, "In House", TODAY.minusDays(1), TODAY.plusDays(2)));
        Booking expected = booking(empty, "Expected", TODAY, TODAY.plusDays(2));

        bookingService.swapSegmentRoomUnit(inHouse.getId(), inHouse.getSegments().get(0).getId(),
                new SwapSegmentRoomUnitInput(expected.getSegments().get(0).getId()));

        assertThat(housekeeping(lived)).isEqualTo(HousekeepingStatus.DIRTY);
        assertThat(housekeeping(empty)).isEqualTo(HousekeepingStatus.CLEAN);
        assertThat(history(inHouse)).endsWith("; " + lived.getLabel() + " marked dirty");
        assertThat(history(expected)).doesNotContain("marked dirty");
    }

    /** The one arriving in a room by the swap is not somebody who never left it, due out today or not. */
    @Test
    void aSwapOfTwoGuestsInTheHouse_marksBothRooms_evenWithOneDueOutToday() {
        RoomEntity type = type();
        RoomUnitEntity first = unit(type);
        RoomUnitEntity second = unit(type);
        // The one staying came today: nobody else slept last night in the room the leaving guest's nights go to.
        Booking staying = arrived(booking(first, "Staying", TODAY, TODAY.plusDays(2)));
        Booking leaving = arrived(booking(second, "Leaving", TODAY.minusDays(1), TODAY));

        bookingService.swapSegmentRoomUnit(staying.getId(), staying.getSegments().get(0).getId(),
                new SwapSegmentRoomUnitInput(leaving.getSegments().get(0).getId()));

        assertThat(housekeeping(first)).isEqualTo(HousekeepingStatus.DIRTY);
        assertThat(housekeeping(second)).isEqualTo(HousekeepingStatus.DIRTY);
        assertThat(history(staying)).endsWith("; " + first.getLabel() + " marked dirty");
        assertThat(history(leaving)).endsWith("; " + second.getLabel() + " marked dirty");
    }

    @Test
    void undoingAMoveThatTookEffect_marksTheRoomTheGuestGoesBackFrom() {
        RoomEntity type = type();
        RoomUnitEntity first = unit(type);
        RoomUnitEntity second = unit(type);
        Booking guest = arrived(booking(first, "Moved Back", TODAY.minusDays(1), TODAY.plusDays(2)));
        bookingService.relocate(guest.getId(), new RelocationInput(TODAY.toString(), type.getId()).roomUnitId(second.getId()));

        bookingService.undoRelocation(guest.getId(), new RelocationUndoInput(TODAY.toString()));

        assertThat(housekeeping(second)).isEqualTo(HousekeepingStatus.DIRTY);
        assertThat(history(guest)).endsWith("; " + second.getLabel() + " marked dirty");
    }

    /**
     * Two in one room after a planned move. Moving the one who came in on top leaves the room to the earlier guest, who
     * should have left it and has not: not marked. Moving the earlier one out of it marks it - they slept there.
     */
    @Test
    void aRoomAnEarlierGuestHasNotLeft_isNotMarkedByTheOtherOnesMove_andIsByTheirOwn() {
        record Case(LocalDate earlierOut, boolean incomingMoves) {}
        for (Case c : List.of(new Case(TODAY.minusDays(1), true), new Case(TODAY.minusDays(1), false),
                new Case(TODAY, true), new Case(TODAY, false))) {
            LocalDate earlierOut = c.earlierOut();
            boolean incomingMoves = c.incomingMoves();
            RoomEntity type = type();
            RoomUnitEntity shared = unit(type);
            Booking earlier = booking(shared, "Stays On", TODAY.minusDays(3), earlierOut);
            RoomEntity elsewhere = type();
            Booking incoming = booking(unit(elsewhere), "Moves In", TODAY.minusDays(3), TODAY.plusDays(3));
            incoming = bookingService.relocate(incoming.getId(),
                    new RelocationInput(TODAY.toString(), type.getId()).roomUnitId(shared.getId()));
            arrived(earlier);
            arrived(incoming);

            if (incomingMoves) {
                bookingService.assignSegmentRoomUnit(incoming.getId(), incoming.getSegments().get(1).getId(), into(unit(type)));
                assertThat(housekeeping(shared)).isEqualTo(HousekeepingStatus.CLEAN);
            } else {
                bookingService.assignRoomUnit(earlier.getId(), into(unit(type)));
                assertThat(housekeeping(shared)).isEqualTo(HousekeepingStatus.DIRTY);
            }
        }
    }

    /** A guest whose new room is not picked is still living in the old one: not marked by another's move out of it. */
    @Test
    void aRoomAWaitingGuestStillLivesIn_isNotMarkedByTheOtherOnesMove() {
        RoomEntity type = type();
        RoomUnitEntity shared = unit(type);
        RoomEntity elsewhere = type();
        RoomUnitEntity incomingFirst = unit(elsewhere);
        unit(elsewhere);
        Booking waiting = booking(shared, "Waits", TODAY.minusDays(2), TODAY.plusDays(3));
        waiting = bookingService.relocate(waiting.getId(), new RelocationInput(TODAY.toString(), elsewhere.getId()));
        Booking incoming = booking(incomingFirst, "Moves In", TODAY.minusDays(2), TODAY.plusDays(3));
        incoming = bookingService.relocate(incoming.getId(),
                new RelocationInput(TODAY.toString(), type.getId()).roomUnitId(shared.getId()));
        arrived(waiting);
        arrived(incoming);

        bookingService.assignSegmentRoomUnit(incoming.getId(), incoming.getSegments().get(1).getId(), into(unit(type)));

        assertThat(housekeeping(shared)).isEqualTo(HousekeepingStatus.CLEAN);
    }
}
