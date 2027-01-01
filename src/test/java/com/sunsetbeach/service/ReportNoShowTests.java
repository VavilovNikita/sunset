package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.entity.VatSettingsEntity;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingFolio;
import com.sunsetbeach.model.BookingPurpose;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.ForecastDay;
import com.sunsetbeach.model.ManagerReportDay;
import com.sunsetbeach.model.MarketSegmentRow;
import com.sunsetbeach.model.OccupancyReportRow;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.RevenueCode;
import com.sunsetbeach.model.TopProductionRow;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.repository.VatSettingsRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;

/**
 * The room of a marked no-show is neither a sold night nor revenue, in every room report alike: one population
 * ({@link ReportService#segmentsInRange}). "Today" is 20 March 2034 (Bangkok), the period 10-20 March. Every figure is a
 * difference to the same report before the fixture: the reports are property-wide.
 */
@SpringBootTest
@Transactional
class ReportNoShowTests extends AbstractIntegrationTest {

    private static final ZoneId BANGKOK = ZoneId.of("Asia/Bangkok");
    private static final LocalDate FROM = LocalDate.parse("2034-03-10");
    private static final LocalDate TO = LocalDate.parse("2034-03-20");

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(LocalDateTime.parse("2034-03-20T10:00").atZone(BANGKOK).toInstant(), BANGKOK);
        }
    }

    @Autowired private ReportService reportService;
    @Autowired private BookingTrackerService tracker;
    @Autowired private OverstayChargeService chargeService;
    @Autowired private BookingWriter bookingWriter;
    @Autowired private BookingService bookingService;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingSegmentRepository segmentRepository;
    @Autowired private VatSettingsRepository vatSettingsRepository;
    @Autowired private EntityManager entityManager;

    private RoomEntity room;

    @BeforeEach
    void setUp() {
        room = persistRoom();
        VatSettingsEntity vat = vatSettingsRepository.findById(VatSettingsEntity.SINGLETON_ID).orElseThrow();
        vat.setVatRate(new BigDecimal("7.00"));
        vatSettingsRepository.saveAndFlush(vat);
    }

    /** Room nights and room revenue of the period, as each report gives them. */
    private record Figures(long nights, BigDecimal revenue) {
        Figures minus(Figures before) {
            return new Figures(nights - before.nights, revenue.subtract(before.revenue).setScale(2));
        }
    }

    private record All(Figures occupancy, Figures production, Figures segments, Figures manager, long forecastNights, BigDecimal z410, long trackerNights) {}

    private All read() {
        OccupancyReportRow occupancy = reportService.occupancy(FROM.toString(), TO.toString()).getTotal();
        TopProductionRow production = reportService.topProduction(FROM.toString(), TO.toString()).getTotal();
        MarketSegmentRow segments = reportService.marketSegment(FROM.toString(), TO.toString()).getTotal();
        long managerNights = 0;
        BigDecimal managerRevenue = BigDecimal.ZERO;
        for (LocalDate d = FROM; !d.isAfter(TO); d = d.plusDays(1)) {
            ManagerReportDay day = reportService.manager(d.toString()).getToday();
            managerNights += day.getRooms().getOccupied();
            managerRevenue = managerRevenue.add(new BigDecimal(day.getRevenue().getRoomRevenue()));
        }
        long forecast = reportService.forecast(FROM.toString(), TO.toString()).getDays().stream()
                .map(ForecastDay::getTotal).mapToLong(r -> r.getOccupied()).sum();
        BigDecimal z410 = reportService.revenueStatistic(FROM.toString(), TO.toString()).getRows().stream()
                .filter(r -> r.getCode() == RevenueCode.ROOM).map(r -> new BigDecimal(r.getGross())).findFirst().orElseThrow();
        return new All(
                new Figures(occupancy.getRoomNightsSold(), new BigDecimal(occupancy.getRoomRevenue())),
                new Figures(production.getRoomNights(), new BigDecimal(production.getRevenue())),
                new Figures(segments.getRoomNights(), new BigDecimal(segments.getRevenue())),
                new Figures(managerNights, managerRevenue),
                forecast,
                z410,
                tracker.report("2034-03", "2034-03", null).getMonths().get(0).getBookedRoomNights());
    }

    /**
     * Counted: an arrived guest who left (12-14, 2 nights), a guest staying past check-out (15-18 booked, and the nights of
     * the 18th, 19th and tonight: 6), a Tentative booking still to arrive (19-22, two nights inside the period), and a paid
     * past stay whose check-in was never recorded (10-12, still EXPECTED). 12 nights at ฿1,000. Not counted: a no-show (12-15).
     */
    @Test
    void noShowsAreInNoReport_aPastStayNeverCheckedInIs_andTheReportsAgree() {
        All before = read();
        ManagerReportDay twelfthBefore = reportService.manager("2034-03-12").getToday();

        BookingEntity noShow = stay("2034-03-12", "2034-03-15", BookingStatus.CONFIRMED, OccupancyStatus.NO_SHOW);
        stay("2034-03-10", "2034-03-12", BookingStatus.PAID, OccupancyStatus.EXPECTED);
        stay("2034-03-12", "2034-03-14", BookingStatus.CONFIRMED, OccupancyStatus.CHECKED_OUT);
        BookingEntity overstaying = stay("2034-03-15", "2034-03-18", BookingStatus.CONFIRMED, OccupancyStatus.CHECKED_IN);
        stay("2034-03-19", "2034-03-22", BookingStatus.NEW, OccupancyStatus.EXPECTED);
        chargeService.reconcile(overstaying.getId());
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE \"Booking\" SET \"updatedAt\" = ?1 WHERE id = ?2")
                .setParameter(1, LocalDateTime.parse("2034-03-12T13:00")).setParameter(2, noShow.getId()).executeUpdate();
        entityManager.clear();

        All after = read();
        Figures expected = new Figures(12, new BigDecimal("12000.00"));
        assertThat(after.occupancy().minus(before.occupancy())).isEqualTo(expected);
        assertThat(after.production().minus(before.production())).isEqualTo(expected);
        assertThat(after.segments().minus(before.segments())).isEqualTo(expected);
        assertThat(after.manager().minus(before.manager())).isEqualTo(expected);
        assertThat(after.forecastNights() - before.forecastNights()).isEqualTo(12);
        assertThat(after.z410().subtract(before.z410())).isEqualByComparingTo("12000.00");
        // The tracker: the same nights without the Tentative booking's two (and its third, on the 21st, which is outside the period anyway).
        assertThat(after.trackerNights() - before.trackerNights()).isEqualTo(10);

        // The manager report still names it: two bookings were due that day, and one was marked no-show.
        ManagerReportDay twelfth = reportService.manager("2034-03-12").getToday();
        assertThat(twelfth.getAccounts().getArrivals() - twelfthBefore.getAccounts().getArrivals()).isEqualTo(2);
        assertThat(twelfth.getAccounts().getNoShows() - twelfthBefore.getAccounts().getNoShows()).isEqualTo(1);
        assertThat(twelfth.getRooms().getOccupied() - twelfthBefore.getRooms().getOccupied()).isEqualTo(1);
    }

    /** A late guest whose stay is still running counts as well: only the no-show mark takes nights out. */
    @Test
    void aGuestWhoIsLate_butWhoseStayIsNotOver_isStillCounted() {
        long before = reportService.occupancy(FROM.toString(), TO.toString()).getTotal().getRoomNightsSold();
        stay("2034-03-18", "2034-03-20", BookingStatus.CONFIRMED, OccupancyStatus.EXPECTED);
        assertThat(reportService.occupancy(FROM.toString(), TO.toString()).getTotal().getRoomNightsSold() - before).isEqualTo(2);
    }

    /** The forecast keeps a no-show as a booked arrival, under the room type of its first night. */
    @Test
    void theForecast_putsANoShowsArrival_underItsFirstRoomType() {
        RoomEntity second = persistRoom();
        BookingEntity booking = new BookingEntity();
        booking.setChannel(BookingChannel.DIRECT);
        booking.setRoomId(second.getId());
        booking.setGuestName("Moved No Show");
        booking.setCheckIn(LocalDate.parse("2034-03-13"));
        booking.setCheckOut(LocalDate.parse("2034-03-15"));
        booking.setTotalPrice(new BigDecimal("2000.00"));
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setOccupancyStatus(OccupancyStatus.NO_SHOW);
        booking = bookingRepository.saveAndFlush(booking);
        segment(booking, room, "2034-03-13", "2034-03-14");
        segment(booking, second, "2034-03-14", "2034-03-15");

        var rows = reportService.forecast("2034-03-13", "2034-03-13").getDays().get(0).getRooms();
        assertThat(rows.stream().filter(r -> room.getId().equals(r.getRoomId().get())).findFirst().orElseThrow()).satisfies(r -> {
            assertThat(r.getArrivals()).isEqualTo(1);
            assertThat(r.getOccupied()).isZero();
        });
        assertThat(rows).noneMatch(r -> second.getId().equals(r.getRoomId().get()) && r.getArrivals() > 0);
    }

    /** What the guest's bill reads: the room as owed, and the VAT inside the whole folio. */
    @Test
    void theFolio_saysWhatTheRoomCounts_andTheVatInside() {
        BookingFolio stayed = bookingService.getFolio(stay("2034-03-12", "2034-03-14", BookingStatus.CONFIRMED, OccupancyStatus.CHECKED_OUT).getId());
        assertThat(stayed.getRoomCharged()).isEqualTo("2000.00");
        assertThat(stayed.getVatRate()).isEqualTo("7.00");
        assertThat(stayed.getVatIncluded()).isEqualTo("130.84"); // 2000 x 7 / 107

        BookingFolio noShow = bookingService.getFolio(stay("2034-03-12", "2034-03-15", BookingStatus.CONFIRMED, OccupancyStatus.NO_SHOW).getId());
        assertThat(noShow.getRoomTotal()).isEqualTo("3000.00");
        assertThat(noShow.getRoomCharged()).isEqualTo("0.00");
        assertThat(noShow.getFolioTotal()).isEqualTo("0.00");
        assertThat(noShow.getVatIncluded()).isEqualTo("0.00");
    }

    private RoomEntity persistRoom() {
        RoomEntity r = new RoomEntity();
        r.setName("No Show Room " + UUID.randomUUID());
        r.setDescription("Room used only by ReportNoShowTests");
        r.setCapacity(2);
        r.setBasePrice(new BigDecimal("1000.00"));
        return roomRepository.saveAndFlush(r);
    }

    private BookingEntity stay(String checkIn, String checkOut, BookingStatus status, OccupancyStatus occupancy) {
        RoomUnitEntity unit = new RoomUnitEntity();
        unit.setRoomId(room.getId());
        unit.setLabel("NC-" + UUID.randomUUID().toString().substring(0, 8));
        unit = roomUnitRepository.saveAndFlush(unit);
        BookingEntity booking = bookingWriter.insertStaff(room, "No Show Guest", "nobody@example.com", "+66800000000", LocalDate.parse(checkIn),
                LocalDate.parse(checkOut), BookingChannel.DIRECT, BookingPurpose.STANDARD, 2, 0, unit.getId(), null);
        booking.setStatus(status);
        booking.setOccupancyStatus(occupancy);
        if (occupancy == OccupancyStatus.CHECKED_OUT) {
            booking.setCheckedOutAt(LocalDate.parse(checkOut).atTime(4, 0));
        }
        BookingEntity saved = bookingRepository.saveAndFlush(booking);
        entityManager.clear();
        return saved;
    }

    private void segment(BookingEntity booking, RoomEntity of, String checkIn, String checkOut) {
        BookingSegmentEntity s = new BookingSegmentEntity();
        s.setBookingId(booking.getId());
        s.setRoomId(of.getId());
        s.setCheckIn(LocalDate.parse(checkIn));
        s.setCheckOut(LocalDate.parse(checkOut));
        s.setTotalPrice(new BigDecimal("1000.00"));
        segmentRepository.saveAndFlush(s);
    }
}
