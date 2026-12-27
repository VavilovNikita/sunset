package com.sunsetbeach.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.JournalEntryEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.ShiftEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.JournalSourceType;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.ShiftStatus;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.JournalEntryRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.ShiftRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.StaffPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Cancelling a folio payment and refunding a guest (V181): who may, what follows in the balance, in {@code PAID}, in the cash
 * shift and in the ledger, and that neither happens twice. Not {@code @Transactional}: the double press is a real race.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FolioCorrectionTests extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private ShiftRepository shiftRepository;
    @Autowired private JournalEntryRepository entryRepository;
    @Autowired private JdbcTemplate jdbc;

    private final List<String> users = new ArrayList<>();
    private String adminAuth;
    private String cashierAuth;
    private ShiftEntity adminShift;
    private ShiftEntity cashierShift;
    private RoomEntity room;
    private BookingEntity booking;

    @BeforeEach
    void setUp() {
        UserEntity admin = saveUser(Role.ADMIN);
        UserEntity cashier = saveUser(Role.CASHIER);
        adminAuth = tokenFor(admin);
        cashierAuth = tokenFor(cashier);
        adminShift = openShift(admin);
        cashierShift = openShift(cashier);

        RoomEntity newRoom = new RoomEntity();
        newRoom.setName("Correction Room " + UUID.randomUUID());
        newRoom.setDescription("Room used only by FolioCorrectionTests");
        newRoom.setCapacity(2);
        newRoom.setBasePrice(new BigDecimal("3500.00"));
        room = roomRepository.saveAndFlush(newRoom);

        BookingEntity b = new BookingEntity();
        b.setChannel(BookingChannel.DIRECT);
        b.setRoomId(room.getId());
        b.setGuestName("Correction Guest");
        b.setGuestEmail("");
        b.setGuestPhone("+66800000000");
        b.setCheckIn(LocalDate.of(2034, 6, 1));
        b.setCheckOut(LocalDate.of(2034, 6, 3));
        b.setTotalPrice(new BigDecimal("7000.00"));
        b.setStatus(BookingStatus.CONFIRMED);
        booking = bookingRepository.saveAndFlush(b);
    }

    @AfterEach
    void cleanUp() {
        String id = booking.getId();
        String sources = "(SELECT id FROM \"JournalEntry\" WHERE \"sourceId\" = ? OR \"sourceId\" IN (SELECT id FROM \"FolioPayment\" WHERE \"bookingId\" = ?))";
        jdbc.update("DELETE FROM \"JournalLine\" WHERE \"entryId\" IN " + sources, id, id);
        jdbc.update("DELETE FROM \"JournalEntry\" WHERE \"reversesEntryId\" IS NOT NULL AND id IN " + sources, id, id);
        jdbc.update("DELETE FROM \"JournalEntry\" WHERE id IN " + sources, id, id);
        jdbc.update("DELETE FROM \"FolioPayment\" WHERE \"bookingId\" = ? AND \"cancelsPaymentId\" IS NOT NULL", id);
        jdbc.update("DELETE FROM \"FolioPayment\" WHERE \"bookingId\" = ?", id);
        jdbc.update("DELETE FROM \"AuditLog\" WHERE \"entityId\" = ?", id);
        bookingRepository.deleteById(id);
        roomRepository.deleteById(room.getId());
        for (String user : users) {
            jdbc.update("DELETE FROM \"AuditLog\" WHERE \"actorUserId\" = ?", user);
            jdbc.update("DELETE FROM \"Shift\" WHERE \"openedByUserId\" = ?", user);
            userRepository.deleteById(user);
        }
    }

    // --- Cancelling ------------------------------------------------------------------------------

    @Test
    void aTypo_isTakenBack_fromTheBalanceThePaidStatusTheCashiersShiftAndTheLedger() throws Exception {
        String typo = pay(cashierAuth, "CASH", "7000"); // 700 was meant
        assertThat(status_()).isEqualTo(BookingStatus.PAID);
        assertThat(shiftCash(cashierShift)).isEqualByComparingTo("7000");

        JsonNode row = body(cancel(adminAuth, typo, "Typed 7000 instead of 700").andExpect(status().isCreated()));

        assertThat(row.get("kind").asText()).isEqualTo("CANCELLATION");
        assertThat(row.get("amount").asText()).isEqualTo("-7000.00");
        assertThat(row.get("cancelsPaymentId").asText()).isEqualTo(typo);
        JsonNode folio = folio();
        assertThat(money(folio, "balanceDue")).isEqualByComparingTo("7000");
        assertThat(money(folio, "paidTotal")).isEqualByComparingTo("0");
        assertThat(money(folio, "settledOutside")).isEqualByComparingTo("0"); // the hole is a debt, not "collected outside"
        assertThat(status_()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(shiftCash(cashierShift)).isEqualByComparingTo("0"); // the drawer it was typed into, not the administrator's
        assertThat(shiftCash(adminShift)).isEqualByComparingTo("0");
        assertLedgerNets("0", "0");
        JsonNode list = payments();
        assertThat(list).hasSize(2);
        assertThat(list.get(0).get("cancelled").asBoolean()).isTrue();
        assertThat(list.get(0).get("amount").asText()).isEqualTo("7000.00"); // the record stays

        pay(cashierAuth, "CASH", "700");
        assertThat(money(folio(), "balanceDue")).isEqualByComparingTo("6300");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM \"AuditLog\" WHERE \"entityId\" = ? AND action::text = 'BOOKING_FOLIO_PAYMENT_CANCELLED' AND summary LIKE '%Typed 7000 instead of 700%'",
                Integer.class, booking.getId())).isEqualTo(1);
    }

    @Test
    void aClosedShift_keepsItsFigures() throws Exception {
        String typo = pay(cashierAuth, "CASH", "1000");
        ShiftEntity closed = shiftRepository.findById(cashierShift.getId()).orElseThrow();
        closed.setStatus(ShiftStatus.CLOSED);
        shiftRepository.saveAndFlush(closed);

        JsonNode row = body(cancel(adminAuth, typo, "Wrong booking").andExpect(status().isCreated()));

        assertThat(row.path("shiftId").isMissingNode() || row.path("shiftId").isNull()).isTrue();
        assertThat(shiftCash(cashierShift)).isEqualByComparingTo("1000");
        assertThat(shiftCash(adminShift)).isEqualByComparingTo("0");
        assertThat(money(folio(), "balanceDue")).isEqualByComparingTo("7000");
    }

    @Test
    void whatAHandSetPaidCoveredOutside_doesNotBecomeADebt() throws Exception {
        String payment = pay(cashierAuth, "CARD", "1000");
        jdbc.update("UPDATE \"Booking\" SET status = 'PAID' WHERE id = ?", booking.getId()); // a row from before PAID needed a payment
        assertThat(money(folio(), "settledOutside")).isEqualByComparingTo("6000");

        cancel(adminAuth, payment, "Never received").andExpect(status().isCreated());

        assertThat(money(folio(), "balanceDue")).isEqualByComparingTo("1000");
        assertThat(money(folio(), "paidTotal")).isEqualByComparingTo("6000");
        assertThat(status_()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void anEntryIsCancelledOnce_andACancellationNotAtAll() throws Exception {
        String payment = pay(cashierAuth, "CARD", "500");
        String cancellation = body(cancel(adminAuth, payment, "Twice").andExpect(status().isCreated())).get("id").asText();
        cancel(adminAuth, payment, "Twice").andExpect(status().isConflict());
        cancel(adminAuth, cancellation, "Undo").andExpect(status().isConflict());
        cancel(adminAuth, UUID.randomUUID().toString(), "No such payment").andExpect(status().isNotFound());
        assertThat(payments()).hasSize(2);
    }

    @Test
    void twoPressesAtOnce_cancelOnce_andRefundOnce() throws Exception {
        String wrong = pay(cashierAuth, "CARD", "500");
        assertThat(race(() -> cancel(adminAuth, wrong, "Race").andReturn().getResponse().getStatus())).containsExactlyInAnyOrder(201, 409);
        assertThat(money(folio(), "paidTotal")).isEqualByComparingTo("0");

        pay(cashierAuth, "CARD", "2000");
        cancelTheBooking();
        assertThat(race(() -> refund(adminAuth, "CARD", "500", "Race", "2000").andReturn().getResponse().getStatus())).containsExactlyInAnyOrder(201, 409);
        assertThat(money(folio(), "creditBalance")).isEqualByComparingTo("1500");
    }

    // --- Refunding -------------------------------------------------------------------------------

    @Test
    void aCancelledBookingsDeposit_isRefunded_fromTheAdministratorsDrawer() throws Exception {
        String deposit = pay(cashierAuth, "CASH", "2000");
        refund(adminAuth, "CASH", "2000", "Nothing to refund yet", "0").andExpect(status().isConflict());
        cancelTheBooking();
        assertThat(money(folio(), "creditBalance")).isEqualByComparingTo("2000");

        refund(adminAuth, "CASH", "2000.01", "Too much", "2000").andExpect(status().isConflict());
        JsonNode row = body(refund(adminAuth, "CASH", "2000", "Booking cancelled", "2000").andExpect(status().isCreated()));

        assertThat(row.get("amount").asText()).isEqualTo("-2000.00");
        assertThat(money(folio(), "creditBalance")).isEqualByComparingTo("0");
        assertThat(shiftCash(cashierShift)).isEqualByComparingTo("2000");
        assertThat(shiftCash(adminShift)).isEqualByComparingTo("-2000");
        assertLedgerNets("0", "0");

        // The deposit can't be cancelled under a refund; the refund can, and the credit is back.
        cancel(adminAuth, deposit, "Order matters").andExpect(status().isConflict());
        cancel(adminAuth, row.get("id").asText(), "The guest did not come for it").andExpect(status().isCreated());
        assertThat(money(folio(), "creditBalance")).isEqualByComparingTo("2000");
        assertThat(shiftCash(adminShift)).isEqualByComparingTo("0");
        assertLedgerNets("2000", "-2000");
    }

    /** Nothing is owed for a no-show, so its room is refundable - and must not stay "paid" for the case they come after all. */
    @Test
    void aPaidNoShow_refunded_isNotPaidAnyMore() throws Exception {
        pay(cashierAuth, "CARD", "7000");
        jdbc.update("UPDATE \"Booking\" SET \"occupancyStatus\" = 'NO_SHOW' WHERE id = ?", booking.getId());

        refund(adminAuth, "CARD", "7000", "Did not come", "7000").andExpect(status().isCreated());

        assertThat(status_()).isEqualTo(BookingStatus.CONFIRMED);
        assertLedgerNets("0", "0");
        BookingEntity b = bookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(b.getOccupancyStatus()).isEqualTo(OccupancyStatus.NO_SHOW);
        jdbc.update("UPDATE \"Booking\" SET \"occupancyStatus\" = 'EXPECTED' WHERE id = ?", booking.getId());
        assertThat(money(folio(), "balanceDue")).isEqualByComparingTo("7000");
    }

    @Test
    void cashIsNotRefundedWithoutAnOpenShift() throws Exception {
        pay(cashierAuth, "CARD", "1000");
        cancelTheBooking();
        jdbc.update("UPDATE \"Shift\" SET status = 'CLOSED' WHERE id = ?", adminShift.getId());
        refund(adminAuth, "CASH", "1000", "No shift", "1000").andExpect(status().isConflict());
        refund(adminAuth, "CARD", "1000", "To the card", "1000").andExpect(status().isCreated());
    }

    // --- Who, and what is asked --------------------------------------------------------------------

    @Test
    void onlyAnAdministrator_andOnlyWithAReasonAndMoney() throws Exception {
        String payment = pay(cashierAuth, "CARD", "1000");
        for (String auth : List.of(cashierAuth, tokenFor(saveUser(Role.MANAGER)), tokenFor(saveUser(Role.WAITER)))) {
            cancel(auth, payment, "Not mine to do").andExpect(status().isForbidden());
            refund(auth, "CARD", "1", "Not mine to do", "0").andExpect(status().isForbidden());
        }
        cancel(adminAuth, payment, "   ").andExpect(status().isBadRequest());
        cancelTheBooking();
        refund(adminAuth, "CARD", "10", " ", "1000").andExpect(status().isBadRequest());
        refund(adminAuth, "CARD", "10.005", "Satang", "1000").andExpect(status().isBadRequest());
        refund(adminAuth, "CARD", "-10", "Sign", "1000").andExpect(status().isBadRequest());
        refund(adminAuth, "CARD", "0", "Zero", "1000").andExpect(status().isBadRequest());
        assertThat(payments()).hasSize(1);
    }

    // --- Helpers -----------------------------------------------------------------------------------

    /** Every ledger entry of this booking and its payments: cash and the guest ledger (net debits). */
    private void assertLedgerNets(String cash, String guestLedger) {
        assertThat(ledger("1000")).isEqualByComparingTo(cash);
        assertThat(ledger("1100")).isEqualByComparingTo(guestLedger);
        for (JournalEntryEntity e : entryRepository.findBySourceTypeAndSourceIdOrderByCreatedAtAsc(JournalSourceType.BOOKING, booking.getId())) {
            assertThat(e.getReversesEntryId() != null || entryRepository.existsByReversesEntryId(e.getId())).as("room settlement reversed").isTrue();
        }
    }

    private BigDecimal ledger(String account) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(l.debit - l.credit), 0) FROM \"JournalLine\" l JOIN \"JournalEntry\" e ON e.id = l.\"entryId\""
                        + " WHERE l.\"accountCode\" = ? AND (e.\"sourceId\" = ? OR e.\"sourceId\" IN (SELECT id FROM \"FolioPayment\" WHERE \"bookingId\" = ?))",
                BigDecimal.class, account, booking.getId(), booking.getId());
    }

    private List<Integer> race(Callable<Integer> press) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> together = () -> {
                barrier.await();
                return press.call();
            };
            List<Integer> answers = new ArrayList<>();
            for (Future<Integer> f : List.of(executor.submit(together), executor.submit(together))) {
                answers.add(f.get());
            }
            return answers;
        } finally {
            executor.shutdownNow();
        }
    }

    private void cancelTheBooking() {
        jdbc.update("UPDATE \"Booking\" SET status = 'CANCELLED' WHERE id = ?", booking.getId());
    }

    private BookingStatus status_() {
        return bookingRepository.findById(booking.getId()).orElseThrow().getStatus();
    }

    private BigDecimal shiftCash(ShiftEntity shift) throws Exception {
        return money(body(mockMvc.perform(get("/shifts/" + shift.getId()).header("Authorization", adminAuth)).andExpect(status().isOk())).get("totals"), "folioCash");
    }

    private JsonNode folio() throws Exception {
        return body(mockMvc.perform(get("/bookings/" + booking.getId() + "/folio").header("Authorization", adminAuth)).andExpect(status().isOk()));
    }

    private JsonNode payments() throws Exception {
        return body(mockMvc.perform(get("/bookings/" + booking.getId() + "/folio-payments").header("Authorization", adminAuth)).andExpect(status().isOk()));
    }

    private String pay(String auth, String method, String amount) throws Exception {
        return body(postJson(auth, "/folio-payments", objectMapper.createObjectNode().put("method", method).put("amount", amount))
                .andExpect(status().isCreated())).get("id").asText();
    }

    private ResultActions cancel(String auth, String paymentId, String reason) throws Exception {
        return postJson(auth, "/folio-payments/" + paymentId + "/cancel", objectMapper.createObjectNode().put("reason", reason));
    }

    private ResultActions refund(String auth, String method, String amount, String reason, String expectedCredit) throws Exception {
        return postJson(auth, "/folio-refunds", objectMapper.createObjectNode()
                .put("method", method).put("amount", amount).put("reason", reason).put("expectedCredit", expectedCredit));
    }

    private ResultActions postJson(String auth, String path, JsonNode json) throws Exception {
        return mockMvc.perform(post("/bookings/" + booking.getId() + path)
                .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(json.toString()));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static BigDecimal money(JsonNode node, String field) {
        return new BigDecimal(node.get(field).asText());
    }

    private ShiftEntity openShift(UserEntity user) {
        ShiftEntity shift = new ShiftEntity();
        shift.setOpenedByUserId(user.getId());
        shift.setStatus(ShiftStatus.OPEN);
        return shiftRepository.saveAndFlush(shift);
    }

    private UserEntity saveUser(Role role) {
        UserEntity user = new UserEntity();
        user.setEmail(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.local");
        user.setName(user.getEmail());
        user.setPasswordHash("unused");
        user.setRole(role);
        user.setActive(true);
        user.setTokenVersion(0);
        UserEntity saved = userRepository.saveAndFlush(user);
        users.add(saved.getId());
        return saved;
    }

    private String tokenFor(UserEntity user) {
        return "Bearer " + jwtService.issue(new StaffPrincipal(user.getId(), user.getEmail(), user.getRole()));
    }
}
