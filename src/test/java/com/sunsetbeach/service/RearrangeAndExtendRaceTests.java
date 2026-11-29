package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingRearrangeInput;
import com.sunsetbeach.model.BookingRearrangeStep;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.model.HousekeepingStatus;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.repository.AuditLogRepository;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.support.FixedHotelClockConfig;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * "Rearrange and extend" against a booking taking the proposed room at the same moment: whoever wins, no room ends up
 * holding two stays on a night, and the extension is either wholly done or not at all. Real commits, so not
 * {@code @Transactional}; far-future dates and its own room type.
 */
@SpringBootTest
@Import(FixedHotelClockConfig.class)
class RearrangeAndExtendRaceTests extends AbstractIntegrationTest {

    private static final LocalDate START = LocalDate.parse("2034-09-01");

    @Autowired private BookingService bookingService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingSegmentRepository segmentRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private final List<String> roomIds = new ArrayList<>();

    private static void signIn() {
        StaffPrincipal principal = new StaffPrincipal("race-actor", "rearrange-race@example.com", Role.CASHIER);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of(new SimpleGrantedAuthority("ROLE_CASHIER"))));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        for (String roomId : roomIds) {
            for (BookingEntity booking : bookingRepository.findAll().stream().filter(b -> roomId.equals(b.getRoomId())).toList()) {
                auditLogRepository.deleteAll(
                        auditLogRepository.findAll().stream().filter(e -> booking.getId().equals(e.getEntityId())).toList());
                bookingRepository.deleteById(booking.getId());
            }
            roomUnitRepository.findByRoomId(roomId).forEach(u -> roomUnitRepository.deleteById(u.getId()));
            roomRepository.deleteById(roomId);
        }
        roomIds.clear();
    }

    @Test
    void againstABookingForTheProposedRoom_noNightIsSoldTwice() throws Exception {
        for (int round = 0; round < 5; round++) {
            signIn();
            RoomEntity room = new RoomEntity();
            room.setName("Rearrange Race " + UUID.randomUUID());
            room.setDescription("Used only by RearrangeAndExtendRaceTests");
            room.setCapacity(2);
            room.setBasePrice(new BigDecimal("1000.00"));
            String roomId = roomRepository.saveAndFlush(room).getId();
            roomIds.add(roomId);
            List<String> units = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                RoomUnitEntity unit = new RoomUnitEntity();
                unit.setRoomId(roomId);
                unit.setLabel("RR-" + i + "-" + UUID.randomUUID().toString().substring(0, 6));
                unit.setActive(true);
                unit.setHousekeepingStatus(HousekeepingStatus.CLEAN);
                units.add(roomUnitRepository.saveAndFlush(unit).getId());
            }
            Booking stays = assigned(roomId, units.get(0), "Stays", START, START.plusDays(2));
            assigned(roomId, units.get(0), "Next", START.plusDays(2), START.plusDays(4));
            BookingScheduleInput input =
                    new BookingScheduleInput(stays.getCheckIn(), START.plusDays(3).toString()).roomUnitId(units.get(0));
            BookingScheduleQuote quote = bookingService.quoteSchedule(stays.getId(), input);
            String proposed = quote.getBlockers().get(0).getRoomUnitId();
            BookingRearrangeInput shown = new BookingRearrangeInput(input.getCheckIn(), input.getCheckOut(), units.get(0),
                    List.of(new BookingRearrangeStep(quote.getBlockers().get(0).getSegmentId()).roomUnitId(proposed)));

            CyclicBarrier barrier = new CyclicBarrier(2);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Callable<Boolean> rearrange = () -> attempt(barrier, () -> bookingService.rearrangeAndExtend(stays.getId(), shown, false));
                Callable<Boolean> take = () -> attempt(barrier, () -> bookingService.createStaffBooking(new StaffBookingCreateInput(
                                roomId, "Quicker", START.plusDays(3).toString(), START.plusDays(4).toString(), BookingChannel.WALK_IN, 1)
                        .roomUnitId(proposed)));
                Future<Boolean> first = pool.submit(rearrange);
                Future<Boolean> second = pool.submit(take);
                boolean rearranged = first.get(60, TimeUnit.SECONDS);
                boolean taken = second.get(60, TimeUnit.SECONDS);

                assertThat(rearranged && taken).isFalse();
                String checkOut = bookingService.getById(stays.getId()).getCheckOut();
                assertThat(checkOut).isEqualTo(rearranged ? START.plusDays(3).toString() : START.plusDays(2).toString());
            } finally {
                pool.shutdownNow();
            }
            for (String unit : units) {
                List<BookingSegmentEntity> held = segmentRepository.findAll().stream()
                        .filter(s -> unit.equals(s.getRoomUnitId()))
                        .toList();
                for (BookingSegmentEntity a : held) {
                    assertThat(held).noneMatch(b -> !a.getId().equals(b.getId())
                            && a.getCheckIn().isBefore(b.getCheckOut()) && b.getCheckIn().isBefore(a.getCheckOut()));
                }
            }
        }
    }

    private Booking assigned(String roomId, String unitId, String guest, LocalDate checkIn, LocalDate checkOut) {
        Booking b = bookingService.createStaffBooking(
                new StaffBookingCreateInput(roomId, guest, checkIn.toString(), checkOut.toString(), BookingChannel.WALK_IN, 1));
        return bookingService.assignRoomUnit(b.getId(), new RoomUnitAssignmentInput().roomUnitId(unitId));
    }

    /** True when the write went through; false when it lost with the conflict a person is shown. */
    private static boolean attempt(CyclicBarrier barrier, Runnable write) throws Exception {
        signIn();
        barrier.await(30, TimeUnit.SECONDS);
        try {
            write.run();
            return true;
        } catch (ConflictException e) {
            return false;
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
