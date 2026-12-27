package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.BookingStatusInput;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.support.FixedHotelClockConfig;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/** {@code GET /bookings?spaDate=}: the spa form's guests - the server says who can't be booked that day and why. "Today" is 2034-03-10. */
@SpringBootTest
@Import(FixedHotelClockConfig.class)
@Transactional
class SpaBookingListTests extends AbstractIntegrationTest {

    @Autowired private BookingService bookingService;
    @Autowired private BookingOccupancyService occupancyService;
    @Autowired private jakarta.persistence.EntityManager entityManager;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;

    private RoomEntity room;

    @BeforeEach
    void setUp() {
        RoomEntity r = new RoomEntity();
        r.setName("Spa List Room " + UUID.randomUUID());
        r.setDescription("Used only by SpaBookingListTests");
        r.setCapacity(2);
        r.setBasePrice(new BigDecimal("1000.00"));
        room = roomRepository.saveAndFlush(r);
    }

    private Booking stay(String name, String in, String out, boolean checkedIn) {
        RoomUnitEntity unit = new RoomUnitEntity();
        unit.setRoomId(room.getId());
        unit.setLabel("SL-" + UUID.randomUUID().toString().substring(0, 8));
        unit.setActive(true);
        unit = roomUnitRepository.saveAndFlush(unit);

        Booking b = bookingService.createStaffBooking(new StaffBookingCreateInput(room.getId(), name, in, out, BookingChannel.WALK_IN, 1));
        bookingService.assignRoomUnit(b.getId(), new RoomUnitAssignmentInput().roomUnitId(unit.getId()));
        if (checkedIn) {
            occupancyService.checkIn(b.getId());
        }
        return b;
    }

    @Test
    void servableGuestsAreListed_andOnlyOnesOutsideTheDateCarryAReason() {
        Booking inside = stay("Inside", "2034-03-10", "2034-03-12", true);
        Booking later = stay("Later", "2034-03-15", "2034-03-17", false);
        Booking cancelled = stay("Cancelled", "2034-03-11", "2034-03-12", false);
        bookingService.updateStatus(cancelled.getId(), new BookingStatusInput().status(BookingStatus.CANCELLED));

        entityManager.flush();
        entityManager.clear(); // read back as a request would, not from this transaction's own entities
        List<Booking> list = bookingService.listForSpa("2034-03-09", "2034-03-16", null, null, "2034-03-10");

        assertThat(list).extracting(Booking::getGuestName).contains("Inside", "Later").doesNotContain("Cancelled");
        assertThat(list.stream().filter(b -> b.getId().equals(inside.getId())).findFirst().orElseThrow().getSpaUnavailableReason()).isNull();
        assertThat(list.stream().filter(b -> b.getId().equals(later.getId())).findFirst().orElseThrow().getSpaUnavailableReason())
                .isEqualTo("Stay starts 15 Mar 2034 - change the arrival first");
    }
}
