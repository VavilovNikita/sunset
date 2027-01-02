package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.GuestEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingPurpose;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.GuestRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import java.util.stream.Stream;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;

/**
 * The screens that are open all day ask the database the same number of questions whether two guests are in the hotel or
 * ten, each with a room type, a room and a guest card of their own. One query per row crept in several times unseen: with
 * a few rows nothing is slow, and the dashboard once asked 1,500 for one page.
 */
@SpringBootTest
@Transactional
class ListQueryCountTests extends AbstractIntegrationTest {

    private static final ZoneId BANGKOK = ZoneId.of("Asia/Bangkok");
    private static final LocalDate TODAY = LocalDate.parse("2034-06-15");

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(LocalDateTime.parse("2034-06-15T10:00").atZone(BANGKOK).toInstant(), BANGKOK);
        }
    }

    private enum Read { BOOKINGS, SEARCH, TODAY_BOARD, PROPERTY_MAP, CALENDAR, SPA_GUESTS }

    @Autowired private BookingService bookingService;
    @Autowired private BookingOccupancyService occupancyService;
    @Autowired private PropertyMapService propertyMapService;
    @Autowired private BookingCalendarService calendarService;
    @Autowired private ReportService reportService;
    @Autowired private BookingWriter bookingWriter;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;
    @Autowired private GuestRepository guestRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private EntityManagerFactory entityManagerFactory;

    @ParameterizedTest
    @EnumSource(Read.class)
    void aRead_asksTheSameNumberOfQuestions_howeverManyGuests(Read read) {
        guests(2);
        long few = queries(read);
        guests(8);
        assertThat(queries(read)).as("queries of %s with 10 of each kind of guest instead of 2", read).isEqualTo(few);
    }

    @Test
    void theForecast_asksTheSameNumberOfQuestions_forADayAndForAMonth() {
        guests(3);
        long day = count(() -> reportService.forecast(TODAY.toString(), TODAY.toString()));
        long month = count(() -> reportService.forecast(TODAY.minusDays(15).toString(), TODAY.plusDays(15).toString()));
        // One fewer when no stay runs past the edge of the period: then no nightly prices are read.
        assertThat(month).isLessThanOrEqualTo(day);
    }

    private long queries(Read read) {
        String from = TODAY.minusDays(10).toString();
        String to = TODAY.plusDays(10).toString();
        return count(switch (read) {
            case BOOKINGS -> () -> bookingService.list(from, to, null, null);
            case SEARCH -> () -> bookingService.search(null, from, to, null, null, null, 0, 100);
            case SPA_GUESTS -> () -> bookingService.listForSpa(from, to, null, null, TODAY.toString());
            case TODAY_BOARD -> () -> occupancyService.getTodayBoard();
            case PROPERTY_MAP -> () -> propertyMapService.get();
            case CALENDAR -> () -> calendarService.getCalendar(TODAY.minusDays(10), TODAY.plusDays(10));
        });
    }

    private long count(Runnable read) {
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        long before = statistics.getPrepareStatementCount();
        read.run();
        return statistics.getPrepareStatementCount() - before;
    }

    /** Of each kind {@code n}: staying, due out today, past check-out, arriving today. */
    private void guests(int n) {
        for (int i = 0; i < n; i++) {
            Stream.of(
                    stay(TODAY.minusDays(2), TODAY.plusDays(2), OccupancyStatus.CHECKED_IN),
                    stay(TODAY.minusDays(2), TODAY, OccupancyStatus.CHECKED_IN),
                    stay(TODAY.minusDays(4), TODAY.minusDays(1), OccupancyStatus.CHECKED_IN),
                    stay(TODAY, TODAY.plusDays(2), OccupancyStatus.EXPECTED)).forEach(bookingRepository::save);
        }
    }

    private BookingEntity stay(LocalDate checkIn, LocalDate checkOut, OccupancyStatus occupancy) {
        String mark = UUID.randomUUID().toString().substring(0, 8);
        RoomEntity room = new RoomEntity();
        room.setName("Query Count Room " + mark);
        room.setDescription("Room used only by ListQueryCountTests");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("1000.00"));
        room = roomRepository.saveAndFlush(room);
        RoomUnitEntity unit = new RoomUnitEntity();
        unit.setRoomId(room.getId());
        unit.setLabel("QC-" + mark);
        unit = roomUnitRepository.saveAndFlush(unit);
        GuestEntity guest = new GuestEntity();
        guest.setName("Query Count " + mark);
        guest = guestRepository.saveAndFlush(guest);
        BookingEntity booking = bookingWriter.insertStaff(room, guest.getName(), mark + "@example.com", "+66800000000", checkIn, checkOut,
                BookingChannel.DIRECT, BookingPurpose.STANDARD, 2, 0, unit.getId(), null);
        booking.setGuestId(guest.getId());
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setOccupancyStatus(occupancy);
        return booking;
    }
}
