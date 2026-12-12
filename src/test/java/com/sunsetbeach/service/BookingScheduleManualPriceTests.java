package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.entity.BookingSegmentNightlyRateEntity;
import com.sunsetbeach.repository.BookingSegmentNightlyRateRepository;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.Order;
import com.sunsetbeach.model.OrderCreateInput;
import com.sunsetbeach.model.OrderItemInput;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.Shift;
import com.sunsetbeach.model.ShiftOpenInput;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.OrderRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.service.BookingOccupancyService;
import com.sunsetbeach.service.BookingService;
import com.sunsetbeach.service.OrderService;
import com.sunsetbeach.service.ShiftService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * A booking whose price staff typed at creation keeps that price when its dates are shifted: the agreed nightly prices
 * travel with the nights. Without a typed price the stay behaves as it always did.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BookingScheduleManualPriceTests extends AbstractIntegrationTest {

    private static final ZoneId BANGKOK = ZoneId.of("Asia/Bangkok");
    private static final LocalDate TODAY = LocalDate.parse("2033-05-10");

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2033-05-10T05:00:00Z"), BANGKOK);
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private MenuItemRepository menuItemRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private BookingService bookingService;
    @Autowired private BookingOccupancyService occupancyService;
    @Autowired private OrderService orderService;
    @Autowired private ShiftService shiftService;
    @Autowired private jakarta.persistence.EntityManager entityManager;

    private UserEntity admin;
    private String adminAuth;
    private UserEntity cashierA;
    private String cashierAAuth;
    private UserEntity cashierB;
    private RoomEntity room;
    private RoomUnitEntity unit;
    private MenuItemEntity beer;

    @BeforeEach
    void setUp() {
        admin = saveUser(Role.ADMIN);
        adminAuth = tokenFor(admin);
        cashierA = saveUser(Role.CASHIER);
        cashierAAuth = tokenFor(cashierA);
        cashierB = saveUser(Role.CASHIER);

        RoomEntity newRoom = new RoomEntity();
        newRoom.setName("Rules Room " + UUID.randomUUID());
        newRoom.setDescription("Room used only by BookingScheduleManualPriceTests");
        newRoom.setCapacity(2);
        newRoom.setBasePrice(new BigDecimal("1000.00"));
        room = roomRepository.saveAndFlush(newRoom);
        RoomUnitEntity newUnit = new RoomUnitEntity();
        newUnit.setRoomId(room.getId());
        newUnit.setLabel("Rules Unit " + UUID.randomUUID());
        newUnit.setActive(true);
        unit = roomUnitRepository.saveAndFlush(newUnit);

        beer = menuItem("Rules Beer", MenuDepartment.BAR, true, "100.00");
    }

    private UserEntity saveUser(Role role) {
        UserEntity user = new UserEntity();
        user.setEmail(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.local");
        user.setName(user.getEmail());
        user.setPasswordHash("unused");
        user.setRole(role);
        user.setActive(true);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    private String tokenFor(UserEntity user) {
        return "Bearer " + jwtService.issue(new StaffPrincipal(user.getId(), user.getEmail(), user.getRole()));
    }

    private MenuItemEntity menuItem(String name, MenuDepartment department, boolean available, String price) {
        MenuItemEntity item = new MenuItemEntity();
        item.setName(name + " " + UUID.randomUUID());
        item.setDescription("rules test item");
        item.setCategory("Rules");
        item.setDepartment(department);
        item.setPrice(new BigDecimal(price));
        item.setAvailable(available);
        return menuItemRepository.saveAndFlush(item);
    }

    /** A staff booking with a physical room, arriving {@code TODAY + arrivesInDays}, two nights (฿2,000). */
    private Booking booking(int arrivesInDays) {
        LocalDate checkIn = TODAY.plusDays(arrivesInDays);
        return bookingService.createStaffBooking(
                new StaffBookingCreateInput(room.getId(), "Rules Guest", checkIn.toString(), checkIn.plusDays(2).toString(), BookingChannel.WALK_IN, 1)
                        .roomUnitId(unit.getId()));
    }

    private ResultActions patchStatus(String bookingId, String json) throws Exception {
        return mockMvc.perform(patch("/bookings/" + bookingId).header("Authorization", adminAuth).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions postJson(String url, String auth, String json) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(json);
        if (auth != null) {
            request = request.header("Authorization", auth);
        }
        return mockMvc.perform(request);
    }

    /** The unauthenticated public booking form: a fresh client address per call, so its per-address rate limit never trips. */
    private ResultActions postPublicBooking(String json) throws Exception {
        return mockMvc.perform(post("/bookings").contentType(MediaType.APPLICATION_JSON).content(json).with(request -> {
            request.setRemoteAddr("198.51.100." + (1 + (int) (Math.random() * 250)));
            return request;
        }));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    /** Writes everything and empties the persistence context, so a list/export request re-reads rows (and their lazy associations) from the database. */
    private void flushAndForget() {
        entityManager.flush();
        entityManager.clear();
    }

    private BookingEntity reload(String bookingId) {
        return bookingRepository.findById(bookingId).orElseThrow();
    }

    private Order orderWithBeer(UserEntity opener, int quantity) {
        return orderService.create(new OrderCreateInput().items(java.util.List.of(new OrderItemInput(beer.getId(), quantity))), opener.getId());
    }

    @Autowired private BookingSegmentRepository segmentRepository;
    @Autowired private BookingSegmentNightlyRateRepository nightlyRateRepository;

    /** A staff booking of {@code nights} nights from TODAY + {@code startInDays}; {@code typedTotal} null = the rate plan (฿1,000 a night). */
    private Booking stay(int startInDays, int nights, String typedTotal) {
        LocalDate in = TODAY.plusDays(startInDays);
        StaffBookingCreateInput input = new StaffBookingCreateInput(room.getId(), "Manual Guest", in.toString(), in.plusDays(nights).toString(), BookingChannel.WALK_IN, 1)
                .roomUnitId(unit.getId());
        if (typedTotal != null) {
            input.agreedTotal(typedTotal);
        }
        return bookingService.createStaffBooking(input);
    }

    private BookingScheduleInput dates(int startInDays, int nights) {
        LocalDate in = TODAY.plusDays(startInDays);
        return new BookingScheduleInput(in.toString(), in.plusDays(nights).toString()).roomUnitId(unit.getId());
    }

    private java.util.TreeMap<LocalDate, BigDecimal> rates(String bookingId) {
        var out = new java.util.TreeMap<LocalDate, BigDecimal>();
        for (var segment : segmentRepository.findByBookingIdOrderByCheckInAsc(bookingId)) {
            for (BookingSegmentNightlyRateEntity r : nightlyRateRepository.findBySegmentIdOrderByDateAsc(segment.getId())) {
                out.put(r.getDate(), r.getPrice());
            }
        }
        return out;
    }

    @Test
    void shiftingByADay_keepsTheTypedTotal_andCarriesEachNightsPrice() throws Exception {
        Booking b = stay(5, 2, "12345.50");
        var before = rates(b.getId()).values().stream().toList();

        BookingScheduleQuote quote = bookingService.quoteSchedule(b.getId(), dates(6, 2));
        assertThat(quote.getAvailable()).isTrue();
        assertThat(quote.getTotalPrice()).isEqualTo("12345.50");

        Booking moved = bookingService.updateSchedule(b.getId(), dates(6, 2));
        assertThat(moved.getTotalPrice()).isEqualTo("12345.50");
        assertThat(rates(b.getId()).values().stream().toList()).isEqualTo(before);
        assertThat(rates(b.getId()).firstKey()).isEqualTo(TODAY.plusDays(6));
    }

    @Test
    void shiftingWithAnExtraNight_keepsTheCarriedPrices_andPricesTheAddedNightAtTheRatePlan() throws Exception {
        Booking b = stay(5, 2, "12345.50");

        BookingScheduleQuote quote = bookingService.quoteSchedule(b.getId(), dates(6, 3));
        assertThat(quote.getTotalPrice()).isEqualTo("13345.50");

        Booking moved = bookingService.updateSchedule(b.getId(), dates(6, 3));
        assertThat(moved.getTotalPrice()).isEqualTo("13345.50");
        var rates = rates(b.getId());
        assertThat(rates.get(TODAY.plusDays(8))).isEqualByComparingTo("1000.00");
        assertThat(rates.get(TODAY.plusDays(6)).add(rates.get(TODAY.plusDays(7)))).isEqualByComparingTo("12345.50");
    }

    @Test
    void shiftingWithOneNightLess_dropsTheLastNightWithItsPrice() throws Exception {
        Booking b = stay(5, 3, "10000.00");
        var before = rates(b.getId());
        var firstTwo = before.values().stream().limit(2).reduce(BigDecimal.ZERO, BigDecimal::add);

        BookingScheduleQuote quote = bookingService.quoteSchedule(b.getId(), dates(7, 2));
        assertThat(new BigDecimal(quote.getTotalPrice())).isEqualByComparingTo(firstTwo);
        Booking moved = bookingService.updateSchedule(b.getId(), dates(7, 2));
        assertThat(new BigDecimal(moved.getTotalPrice())).isEqualByComparingTo(firstTwo);
        assertThat(rates(b.getId())).hasSize(2);
    }

    @Test
    void aStayWithoutATypedPrice_isShiftedAsBefore_theNightThatStaysKeepsItsPriceAndTheNewOneIsAtTheRatePlan() throws Exception {
        Booking b = stay(5, 2, null);
        var segment = segmentRepository.findByBookingIdOrderByCheckInAsc(b.getId()).get(0);
        var first = nightlyRateRepository.findBySegmentIdOrderByDateAsc(segment.getId()).stream().filter(r -> r.getDate().equals(TODAY.plusDays(5))).findFirst().orElseThrow();
        first.setPrice(new BigDecimal("3000.00"));
        nightlyRateRepository.saveAndFlush(first);
        segment.setTotalPrice(new BigDecimal("4000.00"));
        segmentRepository.saveAndFlush(segment);

        Booking moved = bookingService.updateSchedule(b.getId(), dates(6, 2));

        // Night 6 stays at 1000, the 5th (3000) goes, the 7th is priced at the rate plan: 2000, not the 4000 a carry would give.
        assertThat(moved.getTotalPrice()).isEqualTo("2000.00");
    }

    @Test
    void movingOneEdge_isUnchanged_aPlainExtensionAddsTheRatePlanNight() throws Exception {
        Booking b = stay(5, 2, "12345.50");
        Booking longer = bookingService.updateSchedule(b.getId(), dates(5, 3));
        assertThat(longer.getTotalPrice()).isEqualTo("13345.50");
    }

    @Test
    void anExplicitReprice_clearsTheTypedPriceFlag_soTheNextShiftIsPricedAsForAnyBooking() throws Exception {
        Booking b = stay(5, 2, "12345.50");
        assertThat(reload(b.getId()).isPriceSetManually()).isTrue();
        String segmentId = segmentRepository.findByBookingIdOrderByCheckInAsc(b.getId()).get(0).getId();

        Booking repriced = bookingService.reprice(b.getId(), new com.sunsetbeach.model.RepriceInput(segmentId));
        assertThat(repriced.getTotalPrice()).isEqualTo("2000.00");
        flushAndForget();
        assertThat(reload(b.getId()).isPriceSetManually()).isFalse();

        // Shifted both dates: the nights keep the rate-plan prices they now have, nothing typed is carried.
        Booking moved = bookingService.updateSchedule(b.getId(), dates(6, 2));
        assertThat(moved.getTotalPrice()).isEqualTo("2000.00");
    }
}
