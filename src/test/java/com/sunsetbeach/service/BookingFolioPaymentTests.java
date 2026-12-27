package com.sunsetbeach.service;
import com.sunsetbeach.AbstractIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.OrderEntity;
import com.sunsetbeach.entity.OrderItemEntity;
import com.sunsetbeach.entity.PaymentEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.ShiftEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.entity.JournalEntryEntity;
import com.sunsetbeach.entity.JournalLineEntity;
import com.sunsetbeach.model.BookingFolio;
import com.sunsetbeach.model.JournalSourceType;
import com.sunsetbeach.repository.JournalEntryRepository;
import com.sunsetbeach.repository.JournalLineRepository;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.BookingStatusInput;
import com.sunsetbeach.model.FolioPayment;
import com.sunsetbeach.model.FolioPaymentInput;
import com.sunsetbeach.model.FolioPaymentMethod;
import com.sunsetbeach.model.PaymentMethod;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.ShiftStatus;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.OrderItemRepository;
import com.sunsetbeach.repository.OrderRepository;
import com.sunsetbeach.repository.PaymentRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.ShiftRepository;
import com.sunsetbeach.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.support.PaidBookings;

/**
 * Covers the fix for a real bug: a ROOM_CHARGE Payment had no way to ever be marked collected,
 * so any booking that ever had one showed as owing it forever - the check-out warning fired on
 * every check-out and RoomChargeDebtBadge never went dark, regardless of what was actually
 * paid. See BookingService#recordFolioPayment's javadoc for the fix and FolioPaymentEntity's
 * for what it deliberately does and doesn't do (no shift linkage, doesn't touch PAID).
 *
 * <p>DB-backed against the ephemeral Testcontainers Postgres, {@code @Transactional} (auto
 * rollback).
 */
@SpringBootTest
@Transactional
class BookingFolioPaymentTests extends AbstractIntegrationTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private ShiftRepository shiftRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private JournalEntryRepository journalEntryRepository;

    @Autowired
    private JournalLineRepository journalLineRepository;

    @Autowired
    private BookingFolioCalculator folioCalculator;

    private RoomEntity room;
    private UserEntity staffUser;

    @BeforeEach
    void setUp() {
        RoomEntity newRoom = new RoomEntity();
        newRoom.setName("Folio Payment Test Room " + UUID.randomUUID());
        newRoom.setDescription("Room used only by BookingFolioPaymentTests");
        newRoom.setCapacity(2);
        newRoom.setBasePrice(new BigDecimal("1000.00"));
        room = roomRepository.saveAndFlush(newRoom);

        UserEntity newUser = new UserEntity();
        newUser.setEmail("cashier-" + UUID.randomUUID() + "@example.com");
        newUser.setName(newUser.getEmail());
        newUser.setPasswordHash("irrelevant-for-this-test");
        newUser.setRole(Role.CASHIER);
        staffUser = userRepository.saveAndFlush(newUser);

        // recordFolioPayment reads the acting user off the security context (same pattern
        // AuditLogService uses) - there's no MockMvc/JWT layer in this service-level test, so
        // it's stubbed directly.
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new StaffPrincipal(staffUser.getId(), staffUser.getEmail(), Role.CASHIER), null, List.of()));
    }

    private BookingEntity persistBooking(BigDecimal totalPrice) {
        BookingEntity booking = new BookingEntity();
        booking.setChannel(BookingChannel.DIRECT);
        booking.setRoomId(room.getId());
        booking.setGuestName("Guest");
        booking.setGuestEmail("guest@example.com");
        booking.setGuestPhone("+66800000000");
        booking.setCheckIn(LocalDate.now());
        booking.setCheckOut(LocalDate.now().plusDays(2));
        booking.setTotalPrice(totalPrice);
        booking.setStatus(BookingStatus.CONFIRMED);
        return bookingRepository.saveAndFlush(booking);
    }

    /** Builds a MenuItem+Order+OrderItem+Shift+ROOM_CHARGE Payment against {@code booking} - mirrors BookingRoomChargeTests's own helper. */
    private void persistRoomChargePayment(BookingEntity booking, BigDecimal amount) {
        MenuItemEntity menuItem = new MenuItemEntity();
        menuItem.setName("Pad Thai");
        menuItem.setDescription("Stir-fried rice noodles");
        menuItem.setCategory("Mains");
        menuItem.setPrice(amount);
        menuItem.setAvailable(true);
        menuItem = menuItemRepository.saveAndFlush(menuItem);

        OrderEntity order = new OrderEntity();
        order.setBookingId(booking.getId());
        order.setOpenedByUserId(staffUser.getId());
        order = orderRepository.saveAndFlush(order);

        OrderItemEntity item = new OrderItemEntity();
        item.setOrderId(order.getId());
        item.setMenuItemId(menuItem.getId());
        item.setQuantity(1);
        item.setUnitPrice(amount);
        orderItemRepository.saveAndFlush(item);

        // CLOSED, not OPEN: this helper may be called more than once per test for the same
        // staffUser, and only one OPEN shift per user is allowed.
        ShiftEntity shift = new ShiftEntity();
        shift.setOpenedByUserId(staffUser.getId());
        shift.setStatus(ShiftStatus.CLOSED);
        shift = shiftRepository.saveAndFlush(shift);

        PaymentEntity payment = new PaymentEntity();
        payment.setOrderId(order.getId());
        payment.setMethod(PaymentMethod.ROOM_CHARGE);
        payment.setAmount(amount);
        payment.setBookingId(booking.getId());
        payment.setRecordedByUserId(staffUser.getId());
        payment.setShiftId(shift.getId());
        paymentRepository.saveAndFlush(payment);
    }

    // --- The actual bug: an unsettled room charge must not haunt the folio forever -------------

    @Test
    void roomCharge_withNoSettlement_showsAsOutstanding() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00"));
        persistRoomChargePayment(booking, new BigDecimal("500.00"));

        BookingFolio folio = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(folio.getRoomChargesTotal())).isEqualByComparingTo("500.00");

        BigDecimal outstanding = bookingService.computeOutstandingBalance(booking.getId());
        assertThat(outstanding).isEqualByComparingTo("1500.00"); // room (not PAID) + charge
    }

    @Test
    void recordFolioPayment_fullAmount_zeroesOutTheRoomChargesBalance() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00"));
        persistRoomChargePayment(booking, new BigDecimal("500.00"));

        FolioPayment recorded = bookingService.recordFolioPayment(
                booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "500.00"));
        assertThat(recorded.getAmount()).isEqualTo("500.00");
        assertThat(recorded.getMethod()).isEqualTo(FolioPaymentMethod.CARD);
        assertThat(recorded.getRecordedByUserId()).isEqualTo(staffUser.getId());

        BookingFolio folio = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(folio.getRoomChargesTotal())).isEqualByComparingTo("0.00");

        // The room portion is untouched by this - settling charges is not settling the room.
        BigDecimal outstanding = bookingService.computeOutstandingBalance(booking.getId());
        assertThat(outstanding).isEqualByComparingTo("1000.00"); // room only, still not PAID
    }

    @Test
    void recordFolioPayment_partialAmount_reducesButDoesNotZeroTheBalance() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00"));
        persistRoomChargePayment(booking, new BigDecimal("500.00"));

        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "200.00"));

        BookingFolio folio = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(folio.getRoomChargesTotal())).isEqualByComparingTo("300.00");
    }

    @Test
    void recordFolioPayment_multiplePartialPayments_accumulate() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00"));
        persistRoomChargePayment(booking, new BigDecimal("900.00"));

        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "300.00"));
        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "300.00"));
        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "300.00"));

        BookingFolio folio = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(folio.getRoomChargesTotal())).isEqualByComparingTo("0.00");

        List<FolioPayment> history = bookingService.listFolioPayments(booking.getId());
        assertThat(history).hasSize(3);
        assertThat(history).extracting(FolioPayment::getMethod).containsOnly(FolioPaymentMethod.CARD);
    }

    // --- Settlement fully clears both the checkout warning and the debt-badge signal -----------

    @Test
    void bookingAlreadyPaid_withRoomChargeFullySettled_hasNoOutstandingBalanceAtAll() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00"));
        persistRoomChargePayment(booking, new BigDecimal("500.00"));
        // The room and the bar charge are both owed; PAID needs the payment for all of it.
        bookingService.updateStatus(booking.getId(), PaidBookings.paidInput(bookingService, booking.getId()));

        BigDecimal outstanding = bookingService.computeOutstandingBalance(booking.getId());
        assertThat(outstanding).isEqualByComparingTo("0.00");

        BookingFolio folio = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(folio.getRoomChargesTotal())).isEqualByComparingTo("0.00");
        // roomChargeCount stays a raw historical count - settling a charge doesn't erase that
        // this stay ever generated one.
        assertThat(folio.getRoomChargeCount()).isEqualTo(1);
    }

    // --- One balance: the room is collected through the folio too, and PAID follows it ----------

    /**
     * The desk's reproduction: a ฿7,000 stay plus a ฿450 restaurant charge. The form used to cap
     * at the ฿450 restaurant part, the "owed" warning went away after it while "Total due ฿7,000"
     * stayed, and marking PAID by hand still showed ฿7,000 due.
     */
    @Test
    void roomAndChargesCollectedThroughTheFolio_balanceReachesZero_andTheBookingBecomesPaid() {
        BookingEntity booking = persistBooking(new BigDecimal("7000.00"));
        persistRoomChargePayment(booking, new BigDecimal("450.00"));
        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("7450.00");

        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "450.00"));
        BookingFolio afterCharges = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(afterCharges.getBalanceDue())).isEqualByComparingTo("7000.00");
        assertThat(new BigDecimal(afterCharges.getRoomChargesTotal())).isEqualByComparingTo("0.00");
        assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.CONFIRMED);

        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "7000.00"));
        BookingFolio settled = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(settled.getFolioTotal())).isEqualByComparingTo("7450.00");
        assertThat(new BigDecimal(settled.getPaidTotal())).isEqualByComparingTo("7450.00");
        assertThat(new BigDecimal(settled.getSettledOutside())).isEqualByComparingTo("0.00");
        assertThat(new BigDecimal(settled.getBalanceDue())).isEqualByComparingTo("0.00");
        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("0.00");
        assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.PAID);
    }

    /** The cash was debited when each folio payment was taken - PAID must not debit it again. */
    @Test
    void autoPaidSettlement_takesTheRoomFromGuestLedger_notCashAgain() {
        BookingEntity booking = persistBooking(new BigDecimal("7000.00"));
        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "7000.00"));

        List<JournalEntryEntity> settlements =
                journalEntryRepository.findBySourceTypeAndSourceIdOrderByCreatedAtAsc(JournalSourceType.BOOKING, booking.getId());
        assertThat(settlements).hasSize(1);
        List<JournalLineEntity> lines =
                journalLineRepository.findByEntryIdInOrderByEntryIdAscLineOrderAsc(List.of(settlements.get(0).getId()));
        BigDecimal cashDebit = debitOn(lines, "1000");
        BigDecimal guestLedgerDebit = debitOn(lines, "1100");
        assertThat(cashDebit).isEqualByComparingTo("0.00");
        assertThat(guestLedgerDebit).isEqualByComparingTo("7000.00");
    }

    /**
     * A PAID row that has no payment behind it - how a booking marked PAID by hand looked before PAID
     * needed a payment (an OTA prepayment; the room was collected outside, the bar wasn't). The API no
     * longer produces one, but such rows exist, and the folio still reads them the same way.
     */
    @Test
    void legacyPaidWithoutPayment_owesOnlyTheUncollectedCharges() {
        BookingEntity booking = persistBooking(new BigDecimal("7000.00"));
        persistRoomChargePayment(booking, new BigDecimal("450.00"));
        booking.setStatus(BookingStatus.PAID);
        bookingRepository.saveAndFlush(booking);

        BookingFolio folio = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(folio.getSettledOutside())).isEqualByComparingTo("7000.00");
        assertThat(new BigDecimal(folio.getBalanceDue())).isEqualByComparingTo("450.00");

        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "450.00"));
        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("0.00");
    }

    // --- A charge made after the room was paid ----------------------------------------------------

    /**
     * The room is paid, then dinner goes to the room. Payments used to be laid over all charges at once, bar first, so the
     * dinner "used up" money that had already paid for the room and the hole it left there read as "settled outside": the
     * guest owed nothing, check-out was silent and the payment form refused the money.
     */
    @Test
    void chargeAfterTheRoomWasPaid_isOwed_andCanBePaid() {
        BookingEntity booking = persistBooking(new BigDecimal("3500.00"));
        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "3500.00"));
        assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.PAID);

        persistRoomChargePayment(booking, new BigDecimal("781.50"));

        BookingFolio folio = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(folio.getSettledOutside())).isEqualByComparingTo("0.00");
        assertThat(new BigDecimal(folio.getRoomChargesTotal())).isEqualByComparingTo("781.50");
        assertThat(new BigDecimal(folio.getBalanceDue())).isEqualByComparingTo("781.50");

        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "781.50"));
        BookingFolio settled = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(settled.getBalanceDue())).isEqualByComparingTo("0.00");
        assertThat(new BigDecimal(settled.getSettledOutside())).isEqualByComparingTo("0.00");
        assertThat(new BigDecimal(settled.getRoomChargesTotal())).isEqualByComparingTo("0.00");
    }

    /** The same through "mark paid" with a payment, with a bar charge before it and two after: only the later two are owed. */
    @Test
    void chargesAfterMarkedPaid_areOwed_theOnesPaidWithTheRoomAreNot() {
        BookingEntity booking = persistBooking(new BigDecimal("7000.00"));
        persistRoomChargePayment(booking, new BigDecimal("450.00"));
        bookingService.updateStatus(booking.getId(), PaidBookings.paidInput(bookingService, booking.getId()));
        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("0.00");

        persistRoomChargePayment(booking, new BigDecimal("300.00"));
        persistRoomChargePayment(booking, new BigDecimal("200.00"));
        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("500.00");

        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "300.00"));
        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("200.00");
    }

    /** A PAID row from before PAID needed a payment, part of its room paid here: what was collected outside stays what it was. */
    @Test
    void legacyPaidWithPartOfTheRoomPaidHere_aLaterChargeIsOwed_andTheOutsidePartDoesNotGrow() {
        BookingEntity booking = persistBooking(new BigDecimal("7000.00"));
        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "2000.00"));
        booking.setStatus(BookingStatus.PAID);
        bookingRepository.saveAndFlush(booking);
        assertThat(new BigDecimal(bookingService.getFolio(booking.getId()).getSettledOutside())).isEqualByComparingTo("5000.00");

        persistRoomChargePayment(booking, new BigDecimal("450.00"));

        BookingFolio folio = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(folio.getSettledOutside())).isEqualByComparingTo("5000.00");
        assertThat(new BigDecimal(folio.getBalanceDue())).isEqualByComparingTo("450.00");
    }

    /** Money left over after the price fell is still the guest's: a later charge takes it before anything is owed. */
    @Test
    void aCreditLeftByALowerPrice_coversALaterCharge() {
        BookingEntity booking = persistBooking(new BigDecimal("7000.00"));
        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "7000.00"));
        booking = bookingRepository.findById(booking.getId()).orElseThrow();
        booking.setTotalPrice(new BigDecimal("6500.00"));
        bookingRepository.saveAndFlush(booking);

        persistRoomChargePayment(booking, new BigDecimal("300.00"));
        BookingFolio withinCredit = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(withinCredit.getBalanceDue())).isEqualByComparingTo("0.00");
        assertThat(new BigDecimal(withinCredit.getCreditBalance())).isEqualByComparingTo("200.00");
        assertThat(new BigDecimal(withinCredit.getRoomChargesTotal())).isEqualByComparingTo("0.00");

        persistRoomChargePayment(booking, new BigDecimal("350.00"));
        BookingFolio beyondIt = bookingService.getFolio(booking.getId());
        assertThat(new BigDecimal(beyondIt.getCreditBalance())).isEqualByComparingTo("0.00");
        assertThat(new BigDecimal(beyondIt.getSettledOutside())).isEqualByComparingTo("0.00");
        assertThat(new BigDecimal(beyondIt.getBalanceDue())).isEqualByComparingTo("150.00");
    }

    /** The booking lists read many folios at once, by the same rule. */
    @Test
    void chargeAfterTheRoomWasPaid_isOwedInTheBatchedReadToo() {
        BookingEntity booking = persistBooking(new BigDecimal("3500.00"));
        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "3500.00"));
        persistRoomChargePayment(booking, new BigDecimal("781.50"));

        BookingEntity fresh = bookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(folioCalculator.breakdowns(List.of(fresh)).get(fresh.getId()).balanceDue()).isEqualByComparingTo("781.50");
    }

    /** Part paid earlier, the rest with the status change: both are folio payments, so the settlement takes the whole room from Guest Ledger. */
    @Test
    void partOfTheRoomPaidThenMarkedPaidWithThePayment_settlementTakesTheWholeRoomFromGuestLedger() {
        BookingEntity booking = persistBooking(new BigDecimal("7000.00"));
        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "2000.00"));
        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("5000.00");

        bookingService.updateStatus(booking.getId(), PaidBookings.paidInput(bookingService, booking.getId()));

        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("0.00");
        assertThat(bookingService.listFolioPayments(booking.getId())).hasSize(2);
        JournalEntryEntity settlement =
                journalEntryRepository.findBySourceTypeAndSourceIdOrderByCreatedAtAsc(JournalSourceType.BOOKING, booking.getId()).get(0);
        List<JournalLineEntity> lines = journalLineRepository.findByEntryIdInOrderByEntryIdAscLineOrderAsc(List.of(settlement.getId()));
        assertThat(debitOn(lines, "1100")).isEqualByComparingTo("7000.00");
        assertThat(debitOn(lines, "1000")).isEqualByComparingTo("0.00");
    }

    @Test
    void cancelledBooking_owesNothingForTheRoom() {
        BookingEntity booking = persistBooking(new BigDecimal("7000.00"));
        persistRoomChargePayment(booking, new BigDecimal("450.00"));
        bookingService.updateStatus(booking.getId(), new BookingStatusInput().status(BookingStatus.CANCELLED));

        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("450.00");
    }

    @Test
    void folioPayment_isLinkedToTheRecordersOpenShift() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00"));
        ShiftEntity shift = new ShiftEntity();
        shift.setOpenedByUserId(staffUser.getId());
        shift.setStatus(ShiftStatus.OPEN);
        shift = shiftRepository.saveAndFlush(shift);

        FolioPayment payment = bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CASH, "400.00"));

        assertThat(payment.getShiftId().get()).isEqualTo(shift.getId());
    }

    @Test
    void cashWithoutAnOpenShift_isRefused_byTheFormAndByMarkPaid_cardIsNot() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00"));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> bookingService.recordFolioPayment(
                        booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CASH, "400.00")))
                .isInstanceOf(ConflictException.class).hasMessageContaining("open cash shift");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> bookingService.updateStatus(booking.getId(),
                        new BookingStatusInput().status(BookingStatus.PAID).payment(new FolioPaymentInput(FolioPaymentMethod.CASH, "1000.00"))))
                .isInstanceOf(ConflictException.class).hasMessageContaining("open cash shift");
        assertThat(bookingService.listFolioPayments(booking.getId())).isEmpty();

        bookingService.recordFolioPayment(booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "400.00"));
        assertThat(bookingService.computeOutstandingBalance(booking.getId())).isEqualByComparingTo("600.00");
    }

    private static BigDecimal debitOn(List<JournalLineEntity> lines, String accountCode) {
        return lines.stream()
                .filter(l -> l.getAccountCode().equals(accountCode))
                .map(JournalLineEntity::getDebit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // --- Guardrails ------------------------------------------------------------------------------

    @Test
    void recordFolioPayment_exceedingWhatIsOutstanding_isRejected() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00"));
        persistRoomChargePayment(booking, new BigDecimal("500.00"));

        // The cap is the whole balance - room (not PAID) + charge - not the charges alone.
        assertThatCode(() -> bookingService.recordFolioPayment(
                        booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "1500.01")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("overpay")
                .hasMessageContaining("฿1,500 is currently outstanding");

        // Rejected write must not have recorded anything.
        assertThat(bookingService.listFolioPayments(booking.getId())).isEmpty();
    }

    @Test
    void recordFolioPayment_whenNothingIsOutstanding_isRejected() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00")); // no room charge at all
        bookingService.updateStatus(booking.getId(), PaidBookings.paidInput(bookingService, booking.getId())); // paid in full

        assertThatCode(() -> bookingService.recordFolioPayment(
                        booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "0.01")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("overpay");
    }

    @Test
    void recordFolioPayment_zeroOrNegativeAmount_isRejected() {
        BookingEntity booking = persistBooking(new BigDecimal("1000.00"));
        persistRoomChargePayment(booking, new BigDecimal("500.00"));

        assertThatCode(() -> bookingService.recordFolioPayment(
                        booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "0.00")))
                .isInstanceOf(ValidationException.class);
        assertThatCode(() -> bookingService.recordFolioPayment(
                        booking.getId(), new FolioPaymentInput(FolioPaymentMethod.CARD, "-50.00")))
                .isInstanceOf(ValidationException.class);
    }
}
