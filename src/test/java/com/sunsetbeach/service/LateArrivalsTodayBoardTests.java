package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.model.TodayBoardEntry;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.support.MutableClock;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;

/** Yesterday's guests who have not come yet stay on the Today board until 06:00, and can be checked in from it. */
@SpringBootTest
@Transactional
class LateArrivalsTodayBoardTests extends AbstractIntegrationTest {

    private static final MutableClock CLOCK = new MutableClock("2034-03-10T12:00");

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return CLOCK;
        }
    }

    @Autowired private BookingService bookingService;
    @Autowired private BookingOccupancyService occupancyService;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;

    private Booking oneNight;

    @BeforeEach
    void setUp() {
        CLOCK.set("2034-03-10T12:00");
        RoomEntity room = new RoomEntity();
        room.setName("Late Arrival Room " + UUID.randomUUID());
        room.setDescription("Room used only by LateArrivalsTodayBoardTests");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("1000.00"));
        room = roomRepository.saveAndFlush(room);
        RoomUnitEntity unit = new RoomUnitEntity();
        unit.setRoomId(room.getId());
        unit.setLabel("Late " + UUID.randomUUID());
        unit.setActive(true);
        unit = roomUnitRepository.saveAndFlush(unit);
        oneNight = bookingService.createStaffBooking(new StaffBookingCreateInput(
                room.getId(), "Late Guest", "2034-03-10", "2034-03-11", BookingChannel.WALK_IN, 1).roomUnitId(unit.getId()));
    }

    private List<TodayBoardEntry> rows() {
        return occupancyService.getTodayBoard().getArrivingToday().stream()
                .filter(e -> e.getBooking().getId().equals(oneNight.getId())).toList();
    }

    @Test
    void beforeMidnight_isAnOrdinaryArrival() {
        CLOCK.set("2034-03-10T23:59");
        assertThat(rows()).singleElement().satisfies(e -> assertThat(e.getDueYesterday()).isNull());
    }

    @Test
    void untilSixInTheMorning_staysOnTheBoard_marked_andCanBeCheckedIn() {
        CLOCK.set("2034-03-11T05:59");

        assertThat(rows()).singleElement().satisfies(e -> {
            assertThat(e.getDueYesterday()).isEqualTo("Was due yesterday (10 Mar 2034)");
            assertThat(e.getBooking().getCheckInClosedReason()).isNull();
        });
        assertThat(occupancyService.checkIn(oneNight.getId()).getBooking().getOccupancyStatus()).isEqualTo(OccupancyStatus.CHECKED_IN);
    }

    @Test
    void fromSixOn_isTheNightAudits() {
        CLOCK.set("2034-03-11T06:00");
        assertThat(rows()).isEmpty();
    }

    @Test
    void aNoShow_isNotListed() {
        CLOCK.set("2034-03-11T02:00");
        occupancyService.markNoShow(oneNight.getId());
        assertThat(rows()).isEmpty();
    }
}
