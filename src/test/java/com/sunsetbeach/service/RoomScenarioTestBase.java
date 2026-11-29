package com.sunsetbeach.service;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.AuditLogEntity;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingSegment;
import com.sunsetbeach.model.HousekeepingStatus;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
import com.sunsetbeach.model.StaffBookingCreateInput;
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
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.transaction.annotation.Transactional;

/** Room types, bookings and guests in the house for tests about who is in which room. "Today" is pinned to 2034-03-10. */
@SpringBootTest
@Import(FixedHotelClockConfig.class)
@Transactional
abstract class RoomScenarioTestBase extends AbstractIntegrationTest {

    protected static final LocalDate TODAY = LocalDate.parse("2034-03-10");

    @Autowired protected BookingService bookingService;
    @Autowired protected BookingOccupancyService occupancyService;
    @Autowired protected BookingRepository bookingRepository;
    @Autowired protected RoomRepository roomRepository;
    @Autowired protected RoomUnitRepository roomUnitRepository;
    @Autowired protected AuditLogRepository auditLogRepository;

    protected final List<String> bookingIds = new ArrayList<>();

    @BeforeEach
    void signIn() {
        StaffPrincipal principal = new StaffPrincipal("cashier-actor", "room-scenario-actor@example.com", Role.CASHIER);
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

    /** A room type and its units, at 1000 a night. */
    protected record Type(RoomEntity room, List<RoomUnitEntity> units) {
        String id() {
            return room.getId();
        }

        RoomUnitEntity unit(int index) {
            return units.get(index);
        }
    }

    protected Type type(int units) {
        RoomEntity r = new RoomEntity();
        String tag = UUID.randomUUID().toString().substring(0, 8);
        r.setName("Scenario " + tag);
        r.setDescription("Used only by the room scenario tests");
        r.setCapacity(2);
        r.setBasePrice(new BigDecimal("1000.00"));
        RoomEntity room = roomRepository.saveAndFlush(r);
        // Labels sort by their number, so "the first free room" is predictable.
        List<RoomUnitEntity> created = IntStream.range(0, units).mapToObj(i -> {
            RoomUnitEntity u = new RoomUnitEntity();
            u.setRoomId(room.getId());
            u.setLabel("S" + tag + "-" + i);
            u.setActive(true);
            u.setHousekeepingStatus(HousekeepingStatus.CLEAN);
            return roomUnitRepository.saveAndFlush(u);
        }).toList();
        return new Type(room, created);
    }

    protected Booking unassigned(Type type, String guest, LocalDate checkIn, LocalDate checkOut) {
        Booking b = bookingService.createStaffBooking(new StaffBookingCreateInput(
                type.id(), guest, checkIn.toString(), checkOut.toString(), BookingChannel.WALK_IN, 1));
        bookingIds.add(b.getId());
        return b;
    }

    protected Booking booking(Type type, int unit, String guest, LocalDate checkIn, LocalDate checkOut) {
        return bookingService.assignRoomUnit(unassigned(type, guest, checkIn, checkOut).getId(), into(type.unit(unit)));
    }

    /** In the house since the arrival day. */
    protected Booking arrived(Booking booking) {
        BookingEntity entity = bookingRepository.findById(booking.getId()).orElseThrow();
        entity.setOccupancyStatus(OccupancyStatus.CHECKED_IN);
        entity.setCheckedInAt(entity.getCheckIn().atTime(8, 0));
        bookingRepository.saveAndFlush(entity);
        return read(booking);
    }

    protected Booking read(Booking booking) {
        return bookingService.getById(booking.getId());
    }

    protected static RoomUnitAssignmentInput into(RoomUnitEntity unit) {
        return new RoomUnitAssignmentInput().roomUnitId(unit == null ? null : unit.getId());
    }

    protected static String segment(Booking booking, int index) {
        return booking.getSegments().get(index).getId();
    }

    protected HousekeepingStatus housekeeping(RoomUnitEntity unit) {
        return roomUnitRepository.findById(unit.getId()).orElseThrow().getHousekeepingStatus();
    }

    protected AuditLogEntity lastEntry(Booking booking) {
        return auditLogRepository.findAll().stream()
                .filter(e -> booking.getId().equals(e.getEntityId()))
                .max(Comparator.comparing(AuditLogEntity::getCreatedAt))
                .orElseThrow();
    }

    /** Each segment as "from..to label". */
    protected static List<String> parts(Booking booking) {
        return booking.getSegments().stream()
                .map(s -> s.getCheckIn() + ".." + s.getCheckOut() + " " + label(s))
                .toList();
    }

    private static String label(BookingSegment segment) {
        return segment.getRoomUnit() == null ? "-" : segment.getRoomUnit().getLabel();
    }

    protected static String part(LocalDate from, LocalDate to, RoomUnitEntity unit) {
        return from + ".." + to + " " + (unit == null ? "-" : unit.getLabel());
    }
}
