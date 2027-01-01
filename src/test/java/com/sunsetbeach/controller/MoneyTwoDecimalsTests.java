package com.sunsetbeach.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.MenuDepartment;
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
 * An amount a client sends is money to the satang: three decimals are a 400 in words on the amount's own field,
 * never a 500 and never silently rounded. One request per path that takes an amount.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MoneyTwoDecimalsTests extends AbstractIntegrationTest {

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
        newRoom.setDescription("Room used only by MoneyTwoDecimalsTests");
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

    private static final String THREE = "12.345";

    private JsonNode refused(ResultActions result, String field) throws Exception {
        JsonNode body = body(result.andExpect(status().isBadRequest()));
        String text = body.toString();
        assertThat(text).as("names the field").contains(field);
        assertThat(text).as("says why, in words").contains("2 decimals");
        return body;
    }

    private ResultActions put(String url, String json) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url).header("Authorization", adminAuth)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void aRoomPriceTooLongForTheDatabase_is400OnThePrice_notA500() throws Exception {
        String range = "{\"from\":\"2033-06-01\",\"to\":\"2033-06-01\",\"price\":";
        for (String price : java.util.List.of("1000000", "1000000000000")) {
            String text = body(mockMvc.perform(patch("/pricing/" + room.getId()).header("Authorization", adminAuth)
                    .contentType(MediaType.APPLICATION_JSON).content(range + price + "}")).andExpect(status().isBadRequest())).toString();
            assertThat(text).contains("price").contains("less than ฿1,000,000");
        }
        mockMvc.perform(patch("/pricing/" + room.getId()).header("Authorization", adminAuth)
                .contentType(MediaType.APPLICATION_JSON).content(range + "999999.99}")).andExpect(status().isOk());
    }

    @Test
    void aFolioPayment_ofThreeDecimals_is400_andRecordsNothing() throws Exception {
        Booking b = booking(2);
        refused(postJson("/bookings/" + b.getId() + "/folio-payments", adminAuth, "{\"method\":\"CASH\",\"amount\":\"" + THREE + "\"}"), "amount");
        assertThat(bookingService.listFolioPayments(b.getId())).isEmpty();
    }

    @Test
    void markPaid_withAPaymentOfThreeDecimals_is400_andChangesNothing() throws Exception {
        Booking b = booking(2);
        refused(patchStatus(b.getId(), "{\"status\":\"PAID\",\"payment\":{\"method\":\"CASH\",\"amount\":\"2000.005\"}}"), "amount");
        assertThat(reload(b.getId()).getStatus()).isEqualTo(BookingStatus.NEW);
        assertThat(bookingService.listFolioPayments(b.getId())).isEmpty();
    }

    @Test
    void anAmountTendered_ofThreeDecimals_is400() throws Exception {
        shiftService.open(cashierA.getId(), new ShiftOpenInput());
        Order order = orderWithBeer(cashierA, 1);
        refused(postJson("/orders/" + order.getId() + "/close", cashierAAuth, "{\"method\":\"CASH\",\"amountTendered\":\"100.005\"}"), "amountTendered");
    }

    @Test
    void openingAShift_withAFloatOfThreeDecimals_is400_andClosingWithACountOfThreeDecimals_too() throws Exception {
        refused(postJson("/shifts/open", cashierAAuth, "{\"openingCashFloat\":" + THREE + "}"), "openingCashFloat");
        Shift shift = shiftService.open(cashierA.getId(), new ShiftOpenInput().openingCashFloat(new BigDecimal("500.00")));
        refused(postJson("/shifts/" + shift.getId() + "/close", cashierAAuth, "{\"closingCashCounted\":" + THREE + "}"), "closingCashCounted");
    }

    @Test
    void aTypedPrice_ofThreeDecimals_is400() throws Exception {
        LocalDate in = TODAY.plusDays(3);
        String body = "{\"roomId\":\"" + room.getId() + "\",\"guestName\":\"Rules Guest\",\"checkIn\":\"" + in + "\",\"checkOut\":\"" + in.plusDays(2)
                + "\",\"channel\":\"WALK_IN\",\"adults\":1,\"roomUnitId\":\"" + unit.getId() + "\",\"agreedTotal\":\"" + THREE + "\"}";
        refused(postJson("/bookings/staff", adminAuth, body), "agreedTotal");
    }

    @Test
    void aPayRate_ofThreeDecimals_is400() throws Exception {
        refused(postJson("/employee-pay-rates", adminAuth, "{\"employeeUserId\":\"" + cashierA.getId() + "\",\"dailyRate\":\"" + THREE + "\",\"effectiveFrom\":\"2033-06-01\"}"), "dailyRate");
    }

    @Test
    void aTrackerBaseline_ofThreeDecimals_is400() throws Exception {
        refused(put("/reports/booking-tracker/months/2033-06", "{\"baselineNetRevenue\":\"" + THREE + "\"}"), "baselineNetRevenue");
    }

    @Test
    void aRoomPrice_aPriceRangeAndAMenuPrice_ofThreeDecimals_are400() throws Exception {
        refused(mockMvc.perform(patch("/pricing/" + room.getId()).header("Authorization", adminAuth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"from\":\"2033-06-01\",\"to\":\"2033-06-02\",\"price\":" + THREE + "}")), "price");
        refused(postJson("/menu", adminAuth, "{\"name\":\"Three decimals\",\"description\":\"x\",\"category\":\"Rules\",\"department\":\"BAR\",\"price\":" + THREE + "}"), "price");
    }
}
