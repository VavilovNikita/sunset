package com.sunsetbeach.service;
import com.sunsetbeach.AbstractIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;


import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.OrderItemEntity;
import com.sunsetbeach.entity.PrintJobEntity;
import com.sunsetbeach.entity.PrinterEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.CloseOrderInput;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.Order;
import com.sunsetbeach.model.OrderCancelInput;
import com.sunsetbeach.model.OrderCreateInput;
import com.sunsetbeach.model.OrderItemInput;
import com.sunsetbeach.model.OrderUpdateInput;
import com.sunsetbeach.model.PaymentMethod;
import com.sunsetbeach.model.PrintAttemptResult;
import com.sunsetbeach.model.PrintDocumentType;
import com.sunsetbeach.model.PrintJob;
import com.sunsetbeach.model.PrintJobStatus;
import com.sunsetbeach.model.Printer;
import com.sunsetbeach.model.PrinterCodepage;
import com.sunsetbeach.model.PrinterDepartment;
import com.sunsetbeach.model.PrinterInput;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.Shift;
import com.sunsetbeach.model.ShiftCloseInput;
import com.sunsetbeach.model.ShiftOpenInput;
import com.sunsetbeach.repository.AuditLogRepository;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.OrderItemRepository;
import com.sunsetbeach.repository.PrintJobRepository;
import com.sunsetbeach.repository.PrinterRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.StaffPrincipal;
import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.sunsetbeach.model.PrintLayout;
import com.sunsetbeach.model.PrintLayoutDocument;
import com.sunsetbeach.model.PrintLayoutInput;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

/**
 * DB-backed (real dev Postgres, rolled back after each test): the network-printing feature end
 * to end - kitchen/bar ticket routing by {@code MenuItem.department}, the fail-open contract
 * with a genuinely unreachable printer (operation succeeds, {@code PrintJob} lands in
 * {@code FAILED}), manual retry recovering once the printer is reachable again, and the Z-report
 * keeping ROOM_CHARGE out of the received-money total (same rule as {@link ShiftExportTests}'
 * CSV coverage, now for the printed version). {@code app.printing.max-attempts=1} is forced for
 * the whole class so a single failed automatic attempt is immediately terminal ({@code FAILED})
 * without needing to wait out multiple retries; {@code retryPendingJobs}' background sweep is
 * pushed out to effectively never fire, so it can't race these assertions.
 */
@SpringBootTest
@Transactional
class PrintingTests extends AbstractIntegrationTest {

    @Autowired
    private PrintLayoutService printLayoutService;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.printing.max-attempts", () -> "1");
        registry.add("app.printing.connect-timeout-ms", () -> "1000");
        registry.add("app.printing.retry-interval-ms", () -> "3600000");
        // These assert the delivery outcome inside a rolled-back transaction, where an
        // after-commit attempt never fires - attempt inline. PrintDeliveryInBackgroundTests
        // covers the real (background) path.
        registry.add("app.printing.deliver-in-background", () -> "false");
    }

    @Autowired
    private OrderService orderService;

    @Autowired
    private ShiftService shiftService;

    @Autowired
    private PrinterService printerService;

    @Autowired
    private PrinterRepository printerRepository;

    @Autowired
    private PrintJobRepository printJobRepository;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private java.time.Clock clock;

    private UserEntity cashier;
    private MenuItemEntity kitchenItem;
    private MenuItemEntity barItem;

    // AuditLogService#record runs REQUIRES_NEW (see its own javadoc) - it commits independently
    // of this test's @Transactional rollback, so anything that dismisses a print job during a
    // test leaves a real, permanent row in the dev DB unless cleaned up by hand. Same pattern as
    // UserRoomUnitAuditLogTests's own @AfterEach.
    private final List<String> dismissedJobIdsForAuditCleanup = new ArrayList<>();

    @BeforeEach
    void setUp() {
        UserEntity user = new UserEntity();
        user.setEmail("cashier-" + UUID.randomUUID() + "@example.com");
        user.setName(user.getEmail());
        user.setPasswordHash("irrelevant-for-this-test");
        user.setRole(Role.CASHIER);
        cashier = userRepository.saveAndFlush(user);

        kitchenItem = persistMenuItem("Caesar Salad", MenuDepartment.KITCHEN, "100.00");
        barItem = persistMenuItem("Mojito", MenuDepartment.BAR, "100.00");

        // AuditLogService#record reads the acting user off the security context itself (same
        // pattern as everywhere else this session) - without this, dismissPrintJobs's audit call
        // finds no authentication, throws inside record()'s own try block, and (per record()'s
        // fail-open contract) that failure is silently swallowed, so no row is ever written.
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new StaffPrincipal(cashier.getId(), cashier.getEmail(), Role.CASHIER), null, List.of()));
    }

    @AfterEach
    void cleanUpAuditLog() {
        SecurityContextHolder.clearContext();
        for (String jobId : dismissedJobIdsForAuditCleanup) {
            auditLogRepository.deleteAll(auditLogRepository.findAll().stream()
                    .filter(e -> e.getEntityType() == AuditEntityType.PRINT_JOB && jobId.equals(e.getEntityId()))
                    .toList());
        }
    }

    // --- Ticket routing by MenuItem.department ---

    @Test
    void sendOrder_mixedItems_splitsTicketsByDepartment_kitchenTicketHasNoPrices() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            PrinterEntity kitchenPrinter = persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            PrinterEntity barPrinter = persistPrinter(PrinterDepartment.BAR, fake.port());

            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(
                    order.getId(),
                    List.of(new OrderItemInput(kitchenItem.getId(), 2), new OrderItemInput(barItem.getId(), 1)));
            sendOrder(order.getId());

            List<PrintJobEntity> jobs = jobsFor(order.getId());
            assertThat(jobs).hasSize(2);

            PrintJobEntity kitchenJob = jobs.stream()
                    .filter(j -> j.getSummary().startsWith("Kitchen ticket"))
                    .findFirst()
                    .orElseThrow();
            PrintJobEntity barJob = jobs.stream()
                    .filter(j -> j.getSummary().startsWith("Bar ticket"))
                    .findFirst()
                    .orElseThrow();

            assertThat(kitchenJob.getDocumentType()).isEqualTo(PrintDocumentType.KITCHEN_TICKET);
            assertThat(kitchenJob.getPrinterId()).isEqualTo(kitchenPrinter.getId());
            assertThat(barJob.getDocumentType()).isEqualTo(PrintDocumentType.BAR_TICKET);
            assertThat(barJob.getPrinterId()).isEqualTo(barPrinter.getId());

            String kitchenText = decode(kitchenJob);
            assertThat(kitchenText).contains("2x Caesar Salad");
            assertThat(kitchenText).doesNotContain("Mojito");
            assertThat(kitchenText).doesNotContain("100.00"); // no prices on a kitchen ticket

            String barText = decode(barJob);
            assertThat(barText).contains("1x Mojito");
            assertThat(barText).doesNotContain("Caesar Salad");
            assertThat(barText).doesNotContain("100.00"); // no prices on a bar ticket either

            // Both printers were reachable - delivery actually succeeded, not just queued.
            assertThat(kitchenJob.getStatus()).isEqualTo(PrintJobStatus.SENT);
            assertThat(barJob.getStatus()).isEqualTo(PrintJobStatus.SENT);
        }
    }

    @Test
    void sendOrder_drinksOnly_printsNothingToTheKitchen() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.BAR, fake.port());
            // Deliberately no KITCHEN printer configured for this test.

            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(barItem.getId(), 1)));
            sendOrder(order.getId());

            List<PrintJobEntity> jobs = jobsFor(order.getId());
            assertThat(jobs).hasSize(1);
            assertThat(jobs.get(0).getDocumentType()).isEqualTo(PrintDocumentType.BAR_TICKET);
            assertThat(jobs.get(0).getSummary()).startsWith("Bar ticket");
        }
    }

    // --- Void after send: the station that has the line on paper is told to stop making it ---

    @Test
    void voidAfterSend_printsAVoidTicketToTheSameStation_withTheReason() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());

            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 2)));
            Order sent = sendOrder(order.getId());

            orderService.voidItem(
                    order.getId(),
                    sent.getItems().get(0).getId(),
                    new com.sunsetbeach.model.OrderItemVoidInput("Table left").quantity(1),
                    cashier.getId());

            List<PrintJobEntity> jobs = jobsFor(order.getId());
            assertThat(jobs).hasSize(2);
            String voidText = jobs.stream().map(PrintingTests::decode).filter(t -> t.contains("VOID")).findFirst().orElseThrow();
            assertThat(voidText).contains("1x Caesar Salad").contains("Reason: Table left");
        }
    }

    // --- Re-order after send: the second ticket carries only the delta, never the whole order again ---

    @Test
    void reorderAfterSend_secondTicketContainsOnlyTheNewlyAddedItem_notTheWholeOrderAgain() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());

            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            // Tapping the same item three times, one at a time - mirrors the exact staff workflow
            // this covers, and exercises the merge from OrderItemMergingTests along the way.
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            sendOrder(order.getId());

            List<PrintJobEntity> afterFirstSend = jobsFor(order.getId());
            assertThat(afterFirstSend).hasSize(1);
            assertThat(decode(afterFirstSend.get(0))).contains("3x Caesar Salad");

            // A round after the ticket already went out - no "Send to kitchen" button exists for
            // this in the UI at all; the backend must dispatch it on its own.
            Order reordered = orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            assertThat(reordered.getItems()).hasSize(2); // the sent 3x line, plus a new unsent 1x line

            List<PrintJobEntity> afterReorder = jobsFor(order.getId());
            assertThat(afterReorder).hasSize(2); // one ticket per send, not one growing job
            PrintJobEntity secondTicket = afterReorder.stream()
                    .filter(j -> !j.getId().equals(afterFirstSend.get(0).getId()))
                    .findFirst()
                    .orElseThrow();
            String secondText = decode(secondTicket);
            assertThat(secondText).contains("1x Caesar Salad");
            // The critical assertion: the kitchen must not be told to re-cook the original three.
            assertThat(secondText).doesNotContain("3x Caesar Salad");
            assertThat(secondText).doesNotContain("4x Caesar Salad");
        }
    }

    @Test
    void reorderAfterSend_departmentSplitStillAppliesToTheDelta() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            PrinterEntity kitchenPrinter = persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            PrinterEntity barPrinter = persistPrinter(PrinterDepartment.BAR, fake.port());

            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            sendOrder(order.getId()); // 1 kitchen ticket

            orderService.addItems(order.getId(), List.of(new OrderItemInput(barItem.getId(), 1))); // triggers its own dispatch

            List<PrintJobEntity> jobs = jobsFor(order.getId());
            assertThat(jobs).hasSize(2);
            PrintJobEntity barJob =
                    jobs.stream().filter(j -> j.getPrinterId().equals(barPrinter.getId())).findFirst().orElseThrow();
            PrintJobEntity kitchenJob =
                    jobs.stream().filter(j -> j.getPrinterId().equals(kitchenPrinter.getId())).findFirst().orElseThrow();
            assertThat(decode(barJob)).contains("1x Mojito").doesNotContain("Caesar Salad");
            assertThat(decode(kitchenJob)).contains("1x Caesar Salad").doesNotContain("Mojito");
        }
    }

    // --- Paying sends whatever nobody pressed "Send" for ---

    @Test
    void closeWithoutSend_queuesTheKitchenTicketAtPayment_roomChargeToo() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            persistPrinter(PrinterDepartment.CASHIER, fake.port());
            BookingEntity booking = persistConfirmedBooking();
            shiftService.open(cashier.getId(), new ShiftOpenInput());

            // Exactly as found: add an item, go straight to payment, no Send.
            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 2)));
            Order paid = orderService.close(
                    order.getId(), new CloseOrderInput(PaymentMethod.ROOM_CHARGE).bookingId(booking.getId()), cashier.getId());

            List<PrintJobEntity> tickets = jobsFor(order.getId()).stream()
                    .filter(j -> j.getDocumentType() == PrintDocumentType.KITCHEN_TICKET)
                    .toList();
            assertThat(tickets).hasSize(1);
            assertThat(decode(tickets.get(0))).contains("2x Caesar Salad");
            assertThat(orderItemRepository.findByOrderId(paid.getId())).allSatisfy(i -> assertThat(i.getSentAt()).isNotNull());
        }
    }

    @Test
    void closeAfterPartialSend_sendsOnlyTheUnsentLines_neverRepeatsWhatAlreadyWentOut() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            persistPrinter(PrinterDepartment.BAR, fake.port());
            shiftService.open(cashier.getId(), new ShiftOpenInput());

            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 3)));
            sendOrder(order.getId()); // the 3 salads are on paper
            // An add on a SENT order dispatches itself, so put the drink line back into the
            // "never went out" state directly - the mixed state close has to handle.
            Order withDrink = orderService.addItems(order.getId(), List.of(new OrderItemInput(barItem.getId(), 1)));
            String drinkLineId = withDrink.getItems().stream()
                    .filter(i -> i.getMenuItemId().equals(barItem.getId()))
                    .findFirst()
                    .orElseThrow()
                    .getId();
            OrderItemEntity drinkLine = orderItemRepository.findById(drinkLineId).orElseThrow();
            drinkLine.setSentAt(null);
            orderItemRepository.saveAndFlush(drinkLine);
            printJobRepository.deleteAll(jobsFor(order.getId()).stream()
                    .filter(j -> j.getDocumentType() == PrintDocumentType.BAR_TICKET)
                    .toList());

            orderService.close(order.getId(), new CloseOrderInput(PaymentMethod.CASH), cashier.getId());

            List<PrintJobEntity> jobs = jobsFor(order.getId());
            List<PrintJobEntity> kitchen =
                    jobs.stream().filter(j -> j.getDocumentType() == PrintDocumentType.KITCHEN_TICKET).toList();
            List<PrintJobEntity> bar =
                    jobs.stream().filter(j -> j.getDocumentType() == PrintDocumentType.BAR_TICKET).toList();
            assertThat(kitchen).hasSize(1); // the original send only - no duplicate at payment
            assertThat(bar).hasSize(1);
            assertThat(decode(bar.get(0))).contains("1x Mojito").doesNotContain("Caesar Salad");
        }
    }

    @Test
    void closeAfterFullSend_queuesNoFurtherTickets() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            shiftService.open(cashier.getId(), new ShiftOpenInput());

            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            sendOrder(order.getId());
            orderService.close(order.getId(), new CloseOrderInput(PaymentMethod.CARD), cashier.getId());

            assertThat(jobsFor(order.getId()))
                    .filteredOn(j -> j.getDocumentType() == PrintDocumentType.KITCHEN_TICKET)
                    .hasSize(1);
        }
    }

    // --- Fail-open: an unreachable printer never blocks the order operation ---

    @Test
    void sendOrder_printerUnreachable_orderStillTransitions_printJobEndsFailed() throws IOException {
        persistPrinter(PrinterDepartment.KITCHEN, unreachablePort());

        Order order = orderService.create(new OrderCreateInput(), cashier.getId());
        orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));

        Order sent = sendOrder(order.getId()); // must not throw despite the dead printer

        assertThat(sent.getStatus().getValue()).isEqualTo("SENT");
        List<PrintJobEntity> jobs = jobsFor(order.getId());
        assertThat(jobs).hasSize(1);
        PrintJobEntity job = jobs.get(0);
        assertThat(job.getStatus()).isEqualTo(PrintJobStatus.FAILED);
        assertThat(job.getAttempts()).isEqualTo(1);
        assertThat(job.getLastError()).isNotBlank();
    }

    // --- Manual retry recovers once the printer is reachable again ---

    @Test
    void retryPrintJob_afterPrinterComesBackOnline_succeeds() throws IOException {
        Printer printer = persistPrinterDto(PrinterDepartment.KITCHEN, unreachablePort());

        Order order = orderService.create(new OrderCreateInput(), cashier.getId());
        orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
        sendOrder(order.getId());

        PrintJobEntity failedJob = jobsFor(order.getId()).get(0);
        assertThat(failedJob.getStatus()).isEqualTo(PrintJobStatus.FAILED);

        try (FakePrinter fake = new FakePrinter()) {
            // The printer "comes back online" - point the same Printer row at a reachable host.
            PrinterInput reconnected = new PrinterInput(printer.getName(), PrinterDepartment.KITCHEN, "127.0.0.1");
            reconnected.setPort(fake.port());
            printerService.update(printer.getId(), reconnected);

            PrintJob retried = printerService.retryPrintJob(failedJob.getId(), Role.MANAGER);

            assertThat(retried.getStatus()).isEqualTo(PrintJobStatus.SENT);
            assertThat(retried.getAttempts()).isEqualTo(2); // 1 automatic + 1 manual
        }
    }

    // --- Dismiss: closes a FAILED job as not-actionable without deleting it or changing status ---

    private PrintJobEntity persistFailedJob() throws IOException {
        persistPrinter(PrinterDepartment.KITCHEN, unreachablePort());
        Order order = orderService.create(new OrderCreateInput(), cashier.getId());
        orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
        sendOrder(order.getId());
        return jobsFor(order.getId()).get(0);
    }

    @Test
    void dismissPrintJobs_failedJob_marksItButNeverChangesStatus_andWritesOneAuditEntry() throws IOException {
        PrintJobEntity failed = persistFailedJob();
        dismissedJobIdsForAuditCleanup.add(failed.getId());

        List<PrintJob> dismissed =
                printerService.dismissPrintJobs(List.of(failed.getId()), "printer replaced", Role.WAITER, cashier.getId());

        assertThat(dismissed).hasSize(1);
        PrintJob job = dismissed.get(0);
        assertThat(job.getStatus()).isEqualTo(PrintJobStatus.FAILED); // dismiss never touches status
        assertThat(job.getDismissedAt().orElse(null)).isNotNull();
        assertThat(job.getDismissedByUserId().orElse(null)).isEqualTo(cashier.getId());
        assertThat(job.getDismissNote().orElse(null)).isEqualTo("printer replaced");

        List<com.sunsetbeach.entity.AuditLogEntity> entries = auditLogRepository.findAll().stream()
                .filter(e -> e.getEntityType() == AuditEntityType.PRINT_JOB && failed.getId().equals(e.getEntityId()))
                .toList();
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).getSummary()).contains("printer replaced");
    }

    @Test
    void dismissPrintJobs_excludedFromDefaultAndFailedFilterList_butVisibleWithIncludeDismissed() throws IOException {
        PrintJobEntity failed = persistFailedJob();
        dismissedJobIdsForAuditCleanup.add(failed.getId());
        printerService.dismissPrintJobs(List.of(failed.getId()), null, Role.WAITER, cashier.getId());

        assertThat(printerService.listPrintJobs(null, null, false, Role.MANAGER))
                .extracting(PrintJob::getId).doesNotContain(failed.getId());
        assertThat(printerService.listPrintJobs(PrintJobStatus.FAILED, null, false, Role.MANAGER))
                .extracting(PrintJob::getId).doesNotContain(failed.getId());
        assertThat(printerService.listPrintJobs(PrintJobStatus.FAILED, null, true, Role.MANAGER))
                .extracting(PrintJob::getId).contains(failed.getId());
    }

    @Test
    void dismissPrintJobs_bulk_dismissesEveryJobInOneCall() throws IOException {
        PrintJobEntity a = persistFailedJob();
        PrintJobEntity b = persistFailedJob();
        PrintJobEntity c = persistFailedJob();
        dismissedJobIdsForAuditCleanup.addAll(List.of(a.getId(), b.getId(), c.getId()));

        List<PrintJob> dismissed =
                printerService.dismissPrintJobs(List.of(a.getId(), b.getId(), c.getId()), null, Role.WAITER, cashier.getId());

        assertThat(dismissed).hasSize(3);
        assertThat(dismissed).allSatisfy(j -> assertThat(j.getDismissedAt().orElse(null)).isNotNull());
    }

    @Test
    void dismissPrintJobs_nonFailedJob_isRejected() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            sendOrder(order.getId());
            PrintJobEntity sentJob = jobsFor(order.getId()).get(0);
            assertThat(sentJob.getStatus()).isEqualTo(PrintJobStatus.SENT);

            assertThatThrownBy(() -> printerService.dismissPrintJobs(List.of(sentJob.getId()), null, Role.WAITER, cashier.getId()))
                    .isInstanceOf(ConflictException.class);
        }
    }

    @Test
    void dismissPrintJobs_alreadyDismissed_isRejected() throws IOException {
        PrintJobEntity failed = persistFailedJob();
        dismissedJobIdsForAuditCleanup.add(failed.getId());
        printerService.dismissPrintJobs(List.of(failed.getId()), null, Role.WAITER, cashier.getId());

        assertThatThrownBy(() -> printerService.dismissPrintJobs(List.of(failed.getId()), null, Role.WAITER, cashier.getId()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void dismissPrintJobs_allOrNothing_oneInvalidIdInABatchRejectsTheWholeCall() throws IOException {
        PrintJobEntity valid1 = persistFailedJob();
        PrintJobEntity valid2 = persistFailedJob();
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.BAR, fake.port());
            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(barItem.getId(), 1)));
            sendOrder(order.getId());
            PrintJobEntity notFailed = jobsFor(order.getId()).get(0); // SENT - not dismissable

            assertThatThrownBy(() -> printerService.dismissPrintJobs(
                            List.of(valid1.getId(), notFailed.getId(), valid2.getId()), null, Role.WAITER, cashier.getId()))
                    .isInstanceOf(ConflictException.class);
        }

        // Neither of the otherwise-valid jobs was dismissed - the rejected id must not have a
        // partial effect on the rest of the batch.
        assertThat(printJobRepository.findById(valid1.getId()).orElseThrow().getDismissedAt()).isNull();
        assertThat(printJobRepository.findById(valid2.getId()).orElseThrow().getDismissedAt()).isNull();
    }

    @Test
    void dismissPrintJobs_emptyIds_isRejected() {
        assertThatThrownBy(() -> printerService.dismissPrintJobs(List.of(), null, Role.WAITER, cashier.getId()))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void dismissPrintJobs_waiterRole_documentTypeNotVisible_throwsNotFound_managerCanStillDismissIt() throws IOException {
        PrinterEntity printer = persistPrinter(PrinterDepartment.CASHIER, unreachablePort());
        PrintJob testPageJob = printerService.testPrint(printer.getId()); // TEST_PAGE - not staff-visible
        dismissedJobIdsForAuditCleanup.add(testPageJob.getId());

        assertThatThrownBy(() -> printerService.dismissPrintJobs(List.of(testPageJob.getId()), null, Role.WAITER, cashier.getId()))
                .isInstanceOf(NotFoundException.class);

        List<PrintJob> dismissed = printerService.dismissPrintJobs(List.of(testPageJob.getId()), null, Role.MANAGER, cashier.getId());
        assertThat(dismissed).hasSize(1);
    }

    // --- Z-report: same reconciliation numbers as the CSV export, ROOM_CHARGE excluded from received money ---

    @Test
    void closeShift_printsZReport_roomChargeExcludedFromReceivedTotal() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.CASHIER, fake.port());

            RoomEntity room = new RoomEntity();
            room.setName("Ocean View Suite");
            room.setDescription("A room used only by tests");
            room.setCapacity(2);
            room.setBasePrice(new BigDecimal("1000.00"));
            room = roomRepository.saveAndFlush(room);

            BookingEntity booking = new BookingEntity();
            booking.setChannel(BookingChannel.DIRECT);
            booking.setRoomId(room.getId());
            booking.setGuestName("Jane Doe");
            booking.setGuestEmail("jane@example.com");
            booking.setGuestPhone("+66800000000");
            booking.setCheckIn(LocalDate.now());
            booking.setCheckOut(LocalDate.now().plusDays(1));
            booking.setTotalPrice(new BigDecimal("1000.00"));
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setOccupancyStatus(com.sunsetbeach.model.OccupancyStatus.CHECKED_IN); // a room charge needs a guest in the house
            booking = bookingRepository.saveAndFlush(booking);
            // Forces OrderService.close()'s later bookingRepository.findById() to hydrate a fresh
            // lazy Room proxy instead of reusing this already-managed instance, whose `room`
            // association was never populated - see BookingRoomChargeTests.persistBooking().
            entityManager.clear();

            Shift shift = shiftService.open(cashier.getId(), new ShiftOpenInput().openingCashFloat(new BigDecimal("1000.00")));

            Order cashOrder = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(cashOrder.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 2))); // 200.00
            orderService.close(cashOrder.getId(), new CloseOrderInput(PaymentMethod.CASH), cashier.getId());

            Order cardOrder = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(cardOrder.getId(), List.of(new OrderItemInput(barItem.getId(), 3))); // 300.00
            orderService.close(cardOrder.getId(), new CloseOrderInput(PaymentMethod.CARD), cashier.getId());

            MenuItemEntity suiteDinner = persistMenuItem("Suite Dinner", MenuDepartment.KITCHEN, "5000.00");
            Order roomOrder = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(roomOrder.getId(), List.of(new OrderItemInput(suiteDinner.getId(), 1))); // 5000.00
            orderService.close(
                    roomOrder.getId(),
                    new CloseOrderInput(PaymentMethod.ROOM_CHARGE).bookingId(booking.getId()),
                    cashier.getId());

            shiftService.close(shift.getId(), new ShiftCloseInput().closingCashCounted(new BigDecimal("1200.00")), shift.getOpenedByUserId(), com.sunsetbeach.model.Role.CASHIER);

            PrintJobEntity job = printJobRepository.findAll().stream()
                    .filter(j -> j.getDocumentType() == PrintDocumentType.Z_REPORT)
                    .filter(j -> j.getSummary().contains(shift.getId().substring(0, 8).toUpperCase()))
                    .findFirst()
                    .orElseThrow();

            String text = decode(job);
            assertThat(lineFor(text, "Cash")).endsWith("200.00");
            assertThat(lineFor(text, "Card")).endsWith("300.00");
            assertThat(lineFor(text, "Room charge")).endsWith("5000.00");
            // Received total = cash + card only (500.00), never cash + card + room charge (5500.00).
            assertThat(lineFor(text, "Received total")).endsWith("500.00");
            assertThat(lineFor(text, "Opening float")).endsWith("1000.00");
            assertThat(lineFor(text, "Expected cash")).endsWith("1200.00"); // 1000 float + 200 cash, not the room charge
            assertThat(lineFor(text, "Counted cash")).endsWith("1200.00");
            assertThat(lineFor(text, "Discrepancy")).endsWith("0.00");
        }
    }

    // --- Print-job queue visibility is filtered by caller role, not just gated at the security layer ---

    @Test
    void listPrintJobs_waiterRole_seesKitchenAndBarTicketsNotZReportOrGuestReceipt_andSummariesCarryNoMoney() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            persistPrinter(PrinterDepartment.BAR, fake.port());
            persistPrinter(PrinterDepartment.CASHIER, fake.port());

            Order ticketOrder = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(
                    ticketOrder.getId(),
                    List.of(new OrderItemInput(kitchenItem.getId(), 1), new OrderItemInput(barItem.getId(), 1)));
            sendOrder(ticketOrder.getId()); // -> KITCHEN_TICKET + BAR_TICKET
            // ShiftService.close()'s unsettled-order guard is system-wide (see
            // OrderCloseAndShiftGuardTests) - a SENT order anywhere blocks any shift from
            // closing, so this one must be settled before the shift-close call below.
            orderService.cancel(ticketOrder.getId(), new OrderCancelInput().reason("test cleanup"), cashier.getId(), Role.MANAGER);

            Shift shift = shiftService.open(cashier.getId(), new ShiftOpenInput());
            Order paidOrder = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(paidOrder.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            orderService.close(paidOrder.getId(), new CloseOrderInput(PaymentMethod.CASH), cashier.getId()); // -> GUEST_RECEIPT
            shiftService.close(shift.getId(), new ShiftCloseInput().notes("not counted in this test"), shift.getOpenedByUserId(), com.sunsetbeach.model.Role.CASHIER); // -> Z_REPORT

            // The dev DB this suite runs against may already carry other jobs (e.g. staff manually
            // trying the feature), so these assert set membership, not exact composition -
            // KITCHEN_TICKET/BAR_TICKET/PREBILL can legitimately be visible from elsewhere;
            // Z_REPORT/GUEST_RECEIPT must never be, no matter what else is in the table.
            List<PrintJob> waiterView = printerService.listPrintJobs(null, null, false, Role.WAITER);
            assertThat(waiterView)
                    .extracting(PrintJob::getDocumentType)
                    .contains(PrintDocumentType.KITCHEN_TICKET, PrintDocumentType.BAR_TICKET);
            assertThat(waiterView)
                    .extracting(PrintJob::getDocumentType)
                    .doesNotContain(PrintDocumentType.Z_REPORT, PrintDocumentType.GUEST_RECEIPT, PrintDocumentType.TEST_PAGE);
            // Same filtering for CASHIER - only MANAGER/ADMIN get the cashier-facing documents.
            List<PrintJob> cashierView = printerService.listPrintJobs(null, null, false, Role.CASHIER);
            assertThat(cashierView)
                    .extracting(PrintJob::getDocumentType)
                    .doesNotContain(PrintDocumentType.Z_REPORT, PrintDocumentType.GUEST_RECEIPT, PrintDocumentType.TEST_PAGE);
            // No money in what a waiter is allowed to see - a kitchen/bar ticket's summary is just "what and where".
            assertThat(waiterView).extracting(PrintJob::getSummary).noneMatch(s -> s.matches(".*\\d+\\.\\d{2}.*"));

            List<PrintJob> managerView = printerService.listPrintJobs(null, null, false, Role.MANAGER);
            assertThat(managerView)
                    .extracting(PrintJob::getDocumentType)
                    .contains(
                            PrintDocumentType.KITCHEN_TICKET,
                            PrintDocumentType.BAR_TICKET,
                            PrintDocumentType.GUEST_RECEIPT,
                            PrintDocumentType.Z_REPORT);

            // ?documentType= actually filters, not just ?status=.
            List<PrintJob> zReportsOnly = printerService.listPrintJobs(null, PrintDocumentType.Z_REPORT, false, Role.MANAGER);
            assertThat(zReportsOnly).extracting(PrintJob::getDocumentType).containsOnly(PrintDocumentType.Z_REPORT);

            // ?documentType=BAR_TICKET returns bar tickets only - not the kitchen ticket from the same order.
            List<PrintJob> barTicketsOnly = printerService.listPrintJobs(null, PrintDocumentType.BAR_TICKET, false, Role.WAITER);
            assertThat(barTicketsOnly).extracting(PrintJob::getDocumentType).containsOnly(PrintDocumentType.BAR_TICKET);

            // A CASH guest receipt's summary names the payment method - distinguishable from a room-charge one at a glance.
            PrintJob guestReceipt = managerView.stream()
                    .filter(j -> j.getDocumentType() == PrintDocumentType.GUEST_RECEIPT)
                    .findFirst()
                    .orElseThrow();
            assertThat(guestReceipt.getSummary()).contains("(Cash)");
        }
    }

    @Test
    void printGuestReceipt_roomCharge_summaryNamesGuestNotAmount() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.CASHIER, fake.port());

            RoomEntity room = new RoomEntity();
            room.setName("Ocean View Suite");
            room.setDescription("A room used only by tests");
            room.setCapacity(2);
            room.setBasePrice(new BigDecimal("1000.00"));
            room = roomRepository.saveAndFlush(room);

            BookingEntity booking = new BookingEntity();
            booking.setChannel(BookingChannel.DIRECT);
            booking.setRoomId(room.getId());
            booking.setGuestName("Jane Doe");
            booking.setGuestEmail("jane@example.com");
            booking.setGuestPhone("+66800000000");
            booking.setCheckIn(LocalDate.now());
            booking.setCheckOut(LocalDate.now().plusDays(1));
            booking.setTotalPrice(new BigDecimal("1000.00"));
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setOccupancyStatus(com.sunsetbeach.model.OccupancyStatus.CHECKED_IN); // a room charge needs a guest in the house
            booking = bookingRepository.saveAndFlush(booking);
            entityManager.clear(); // see closeShift_printsZReport_... for why

            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            shiftService.open(cashier.getId(), new ShiftOpenInput());
            orderService.close(
                    order.getId(), new CloseOrderInput(PaymentMethod.ROOM_CHARGE).bookingId(booking.getId()), cashier.getId());

            PrintJob receipt = printerService.listPrintJobs(null, PrintDocumentType.GUEST_RECEIPT, false, Role.MANAGER).stream()
                    .findFirst()
                    .orElseThrow();
            assertThat(receipt.getSummary()).contains("Room charge").doesNotContain("ROOM_CHARGE").contains("Jane Doe");
            assertThat(receipt.getSummary()).doesNotMatch(".*\\d+\\.\\d{2}.*"); // no amount, just method + guest
        }
    }

    @Test
    void printReceipt_paidOrder_printsAMarkedCopy_unpaidOrderIsRejected() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.CASHIER, fake.port());
            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 2)));

            assertThatThrownBy(() -> orderService.printReceipt(order.getId())).isInstanceOf(ConflictException.class);

            shiftService.open(cashier.getId(), new ShiftOpenInput());
            orderService.close(order.getId(), new CloseOrderInput(PaymentMethod.CASH), cashier.getId());

            PrintAttemptResult result = orderService.printReceipt(order.getId());
            assertThat(result.getAttempted()).isTrue();
            assertThat(result.getJob().getStatus()).isEqualTo(PrintJobStatus.SENT);
            PrintJobEntity copy = printJobRepository.findById(result.getJob().getId()).orElseThrow();
            assertThat(copy.getDocumentType()).isEqualTo(PrintDocumentType.GUEST_RECEIPT);
            assertThat(copy.getSummary()).startsWith("Guest receipt copy");
            String text = decode(copy);
            assertThat(text).contains("GUEST RECEIPT - COPY").contains("2x Caesar Salad").contains("200.00").contains("Payment: Cash");
            // 200.00 already includes 7% VAT: 200 x 7 / 107 = 13.08 - a breakdown, never added on top.
            assertThat(text).contains("incl. VAT 7%").contains("13.08");
        }
    }

    private void changeLayout(PrintLayoutDocument doc, java.util.function.UnaryOperator<PrintLayoutInput> change) {
        PrintLayout s = printLayoutService.list().getLayouts().stream().filter(l -> l.getDocumentType() == doc).findFirst().orElseThrow();
        printLayoutService.update(doc, change.apply(new PrintLayoutInput(s.getPaperWidth(), s.getBodyFont(), s.getTitle(), s.getTitleSize(),
                s.getHeaderText(), s.getHeaderBold(), s.getFooterText(), s.getShowLogo(), s.getLogoWidthPercent(), s.getShowTime(),
                s.getItemSize(), s.getShowLocation(), s.getLocationSize(), s.getShowOrderNumber(), s.getShowWaiter(),
                s.getShowItemNotes(), s.getShowVatLine(), s.getShowPaymentMethod(), s.getTotalSize(), s.getTotalBold())));
    }

    @Test
    void printReceipt_followsTheAdminsReceiptLayout() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.CASHIER, fake.port());
            changeLayout(PrintLayoutDocument.RECEIPT, in -> in.title("TAX INVOICE").headerText("Sunset Beach Resort")
                    .footerText("Thank you!").showOrderNumber(false).showVatLine(false));
            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 2)));
            shiftService.open(cashier.getId(), new ShiftOpenInput());
            orderService.close(order.getId(), new CloseOrderInput(PaymentMethod.CASH), cashier.getId());

            PrintAttemptResult result = orderService.printReceipt(order.getId());
            String text = decode(printJobRepository.findById(result.getJob().getId()).orElseThrow());

            assertThat(text).contains("Sunset Beach Resort").contains("TAX INVOICE - COPY").contains("Thank you!")
                    .contains("2x Caesar Salad").contains("Payment: Cash");
            assertThat(text).doesNotContain("GUEST RECEIPT").doesNotContain("(ref").doesNotContain("incl. VAT");
        }
    }

    @Test
    void kitchenAndBarTickets_followTheirOwnLayouts() throws IOException {
        try (FakePrinter kitchen = new FakePrinter(); FakePrinter bar = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, kitchen.port());
            persistPrinter(PrinterDepartment.BAR, bar.port());
            changeLayout(PrintLayoutDocument.KITCHEN_TICKET, in -> in.title("COOK THIS").showWaiter(false).itemSize(2));
            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1), new OrderItemInput(barItem.getId(), 1)));
            sendOrder(order.getId());

            List<PrintJobEntity> jobs = jobsFor(order.getId());
            String kitchenText = decode(jobs.stream().filter(j -> j.getDocumentType() == PrintDocumentType.KITCHEN_TICKET).findFirst().orElseThrow());
            String barText = decode(jobs.stream().filter(j -> j.getDocumentType() == PrintDocumentType.BAR_TICKET).findFirst().orElseThrow());

            assertThat(kitchenText).contains("COOK THIS").doesNotContain("KITCHEN TICKET").doesNotContain("Waiter:").contains("1x Caesar Salad");
            assertThat(kitchenText).contains("\u001d!\u0011"); // GS ! 0x11 - double-size items
            assertThat(barText).contains("BAR TICKET").contains("Waiter:").doesNotContain("\u001d!\u0011");
        }
    }

    @Test
    void retryPrintJob_waiterRole_documentTypeNotVisible_throwsNotFound_managerCanStillRetryIt() throws IOException {
        PrinterEntity printer = persistPrinter(PrinterDepartment.CASHIER, unreachablePort());
        PrintJob testPageJob = printerService.testPrint(printer.getId()); // TEST_PAGE - not staff-visible

        assertThatThrownBy(() -> printerService.retryPrintJob(testPageJob.getId(), Role.WAITER))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> printerService.retryPrintJob(testPageJob.getId(), Role.CASHIER))
                .isInstanceOf(NotFoundException.class);

        PrintJob retried = printerService.retryPrintJob(testPageJob.getId(), Role.MANAGER);
        assertThat(retried.getId()).isEqualTo(testPageJob.getId());
    }

    // --- helpers ---

    private BookingEntity persistConfirmedBooking() {
        RoomEntity room = new RoomEntity();
        room.setName("Ocean View Suite");
        room.setDescription("A room used only by tests");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("1000.00"));
        room = roomRepository.saveAndFlush(room);

        BookingEntity booking = new BookingEntity();
        booking.setChannel(BookingChannel.DIRECT);
        booking.setRoomId(room.getId());
        booking.setGuestName("Jane Doe");
        booking.setGuestEmail("jane@example.com");
        booking.setGuestPhone("+66800000000");
        // Dates are irrelevant to a room charge; fixed so the test never reads the wall clock.
        booking.setCheckIn(LocalDate.of(2030, 1, 10));
        booking.setCheckOut(LocalDate.of(2030, 1, 11));
        booking.setTotalPrice(new BigDecimal("1000.00"));
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setOccupancyStatus(com.sunsetbeach.model.OccupancyStatus.CHECKED_IN); // a room charge needs a guest in the house
        booking = bookingRepository.saveAndFlush(booking);
        entityManager.clear(); // see closeShift_printsZReport_... for why
        return booking;
    }

    private MenuItemEntity persistMenuItem(String name, MenuDepartment department, String price) {
        MenuItemEntity item = new MenuItemEntity();
        item.setName(name);
        item.setDescription("test item");
        item.setCategory("Test");
        item.setDepartment(department);
        item.setPrice(new BigDecimal(price));
        item.setAvailable(true);
        return menuItemRepository.saveAndFlush(item);
    }

    private PrinterEntity persistPrinter(PrinterDepartment department, int port) {
        return printerRepository.findById(persistPrinterDto(department, port).getId()).orElseThrow();
    }

    /**
     * The dev DB this suite runs against is shared with manual/staff testing of the feature, and
     * {@code Printer_one_active_per_department} allows only one active printer per department -
     * so if staff already registered a real one (e.g. while trying the feature out), creating a
     * second active KITCHEN/BAR/CASHIER printer 409s. Repointing the existing row's host/port
     * instead is safe: this method only ever runs inside a {@code @Transactional} test, so the
     * repoint is rolled back with everything else at the end of the test, restoring whatever was
     * configured before.
     */
    private Printer persistPrinterDto(PrinterDepartment department, int port) {
        PrinterInput input = new PrinterInput("Test " + department + " printer " + UUID.randomUUID(), department, "127.0.0.1");
        input.setPort(port);
        return printerRepository
                .findByDepartmentAndIsActiveTrue(department)
                .map(existing -> printerService.update(existing.getId(), input))
                .orElseGet(() -> printerService.create(input));
    }

    private Order sendOrder(String orderId) {
        return orderService.update(orderId, new OrderUpdateInput().status(com.sunsetbeach.model.OrderStatus.SENT));
    }

    private List<PrintJobEntity> jobsFor(String orderId) {
        // PrintJob doesn't carry orderId directly - every summary generated for an order embeds
        // its receipt number (see OrderPrintingService.orderLabel), unique per order.
        String label = "Order #" + orderService.getById(orderId).getNumber();
        return printJobRepository.findAll().stream()
                .filter(j -> j.getSummary().endsWith(label) || j.getSummary().contains(label + " "))
                .toList();
    }

    private static String decode(PrintJobEntity job) {
        return new String(job.getPayload(), PrinterCodepages.charset(PrinterCodepage.PC437));
    }

    /** The two-column line whose trimmed content starts with {@code label} (e.g. "Cash", "Discrepancy"). */
    private static String lineFor(String text, String label) {
        return Arrays.stream(text.split("\n"))
                .map(String::trim)
                .filter(l -> l.startsWith(label))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No line starting with \"" + label + "\" in:\n" + text));
    }

    /** A free loopback TCP port with nothing listening on it - connecting fails fast with "connection refused". */
    private static int unreachablePort() throws IOException {
        try (ServerSocket probe = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))) {
            return probe.getLocalPort();
        }
    }

    /** A minimal always-up "printer": accepts TCP connections on loopback and discards whatever is written. */
    private static final class FakePrinter implements AutoCloseable {
        private final ServerSocket server;
        private final Thread acceptThread;

        FakePrinter() throws IOException {
            server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
            acceptThread = new Thread(this::acceptLoop, "fake-printer-accept");
            acceptThread.setDaemon(true);
            acceptThread.start();
        }

        int port() {
            return server.getLocalPort();
        }

        private void acceptLoop() {
            while (!server.isClosed()) {
                try {
                    Socket socket = server.accept();
                    Thread drain = new Thread(() -> drain(socket), "fake-printer-drain");
                    drain.setDaemon(true);
                    drain.start();
                } catch (IOException e) {
                    break;
                }
            }
        }

        private static void drain(Socket socket) {
            try (socket) {
                socket.getInputStream().readAllBytes();
            } catch (IOException ignored) {
                // Connection torn down - nothing left to drain.
            }
        }

        @Override
        public void close() throws IOException {
            server.close();
        }
    }

    @Test
    void sendOrder_noActivePrinter_saysWhichStationGotNoPaper_andAReadSaysNothing() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            entityManager.createNativeQuery("UPDATE \"Printer\" SET \"isActive\" = false WHERE department = 'BAR'").executeUpdate();
            entityManager.clear();
            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            assertThat(sendOrder(order.getId()).getPrintWarning()).isNull();

            Order more = orderService.addItems(order.getId(), List.of(new OrderItemInput(barItem.getId(), 1)));

            assertThat(more.getPrintWarning())
                    .isEqualTo("No active bar printer, so no ticket was printed there. Tell the bar in person.");
            assertThat(orderService.getById(order.getId()).getPrintWarning()).isNull();
        }
    }

    /** Moved from room A to room B: the ticket, the order and the receipt say B, not the type and not the first room. */
    @Test
    void roomServiceOrder_namesTheRoomTheGuestIsInToday_onTheTicketTheOrderAndTheReceipt() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            persistPrinter(PrinterDepartment.CASHIER, fake.port());
            BookingEntity booking = persistConfirmedBooking();
            LocalDate today = LocalDate.now(clock);
            String first = persistSegment(booking, today.minusDays(2), today);
            String second = persistSegment(booking, today, today.plusDays(2));
            entityManager.clear();

            Order order = orderService.create(new OrderCreateInput().bookingId(booking.getId()), null);
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            Order sent = sendOrder(order.getId());

            assertThat(sent.getRoomLabel()).isEqualTo(second);
            assertThat(orderService.list(null, null, null, null, null, null)).filteredOn(o -> o.getId().equals(order.getId()))
                    .extracting(Order::getRoomLabel).containsExactly(second);
            assertThat(decode(jobsFor(order.getId()).get(0))).contains("Room " + second).doesNotContain(first);

            shiftService.open(cashier.getId(), new ShiftOpenInput());
            orderService.close(order.getId(), new CloseOrderInput(PaymentMethod.ROOM_CHARGE).bookingId(booking.getId()), cashier.getId());
            PrintJobEntity receipt = jobsFor(order.getId()).stream().filter(j -> j.getSummary().startsWith("Guest receipt")).findFirst().orElseThrow();
            assertThat(decode(receipt)).contains("Charged to room: " + second + " (");
        }
    }

    private String persistSegment(BookingEntity booking, LocalDate from, LocalDate to) {
        String unitId = "unit-" + UUID.randomUUID();
        String label = "R" + unitId.substring(5, 11);
        entityManager.createNativeQuery("INSERT INTO \"RoomUnit\" (id, \"roomId\", label) VALUES (?1, ?2, ?3)")
                .setParameter(1, unitId).setParameter(2, booking.getRoomId()).setParameter(3, label).executeUpdate();
        com.sunsetbeach.entity.BookingSegmentEntity segment = new com.sunsetbeach.entity.BookingSegmentEntity();
        segment.setBookingId(booking.getId());
        segment.setRoomId(booking.getRoomId());
        segment.setRoomUnitId(unitId);
        segment.setCheckIn(from);
        segment.setCheckOut(to);
        segment.setTotalPrice(new BigDecimal("500.00"));
        entityManager.persist(segment);
        entityManager.flush();
        return label;
    }

    /** ESC p opens the cash drawer, GS V cuts the paper: typed into a note they must reach the printer as nothing. */
    @Test
    void aNoteWithPrinterCommands_printsAsWords() {
        String text = "no\u001Bp\u0000 ice\u001DV\u0001\nplease\u007F";
        assertThat(EscPosBuilder.withoutControls(text)).isEqualTo("nop iceV please");
        assertThat(EscPosBuilder.withoutControls("ไม่เผ็ด – 2x")).isEqualTo("ไม่เผ็ด – 2x");
    }

    /** Changing a line used to move it to the end of the ticket: the read had no order at all. */
    @Test
    void theLinesKeepTheOrderTheyWereAddedIn_whateverIsChangedLater() {
        Order order = orderService.create(new OrderCreateInput(), cashier.getId());
        orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
        Order two = orderService.addItems(order.getId(), List.of(new OrderItemInput(barItem.getId(), 1)));
        orderService.updateItem(order.getId(), two.getItems().get(0).getId(), new OrderItemInput(kitchenItem.getId(), 5));
        entityManager.flush();
        entityManager.clear();

        assertThat(orderService.getById(order.getId()).getItems()).extracting(i -> i.getMenuItemId())
                .containsExactly(kitchenItem.getId(), barItem.getId());
    }

    /** One basket: every line is written in the same millisecond, and the random id used to decide which came first. */
    @Test
    void oneBasket_keepsItsOrder_onScreenAndOnTheTicket() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            List<String> names = List.of("Soup", "Starter", "Salad", "Main", "Side", "Cheese", "Dessert", "Coffee");
            List<MenuItemEntity> dishes = names.stream().map(n -> persistMenuItem(n, MenuDepartment.KITCHEN, "50.00")).toList();
            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), dishes.stream().map(d -> new OrderItemInput(d.getId(), 1)).toList());
            entityManager.flush();
            entityManager.createNativeQuery("UPDATE \"OrderItem\" SET \"createdAt\" = now() WHERE \"orderId\" = ?1").setParameter(1, order.getId()).executeUpdate();
            entityManager.clear();

            assertThat(sendOrder(order.getId()).getItems()).extracting(i -> i.getMenuItemId()).containsExactlyElementsOf(dishes.stream().map(MenuItemEntity::getId).toList());
            assertThat(orderService.list(null, null, null, null, null, null)).filteredOn(o -> o.getId().equals(order.getId())).singleElement()
                    .satisfies(o -> assertThat(o.getItems()).extracting(i -> i.getMenuItemId()).containsExactlyElementsOf(dishes.stream().map(MenuItemEntity::getId).toList()));
            assertThat(decode(jobsFor(order.getId()).get(0))).containsSubsequence(names);
        }
    }

    /** The guest's round goes to the kitchen alone; the waiter's Send afterwards prints only the waiter's lines: nothing twice, nothing missed. */
    @Test
    void aGuestsRoundOnAnOrderNotSentYet_printsAtOnce_andTheWaitersSendPrintsTheRest() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            MenuItemEntity soup = persistMenuItem("Tom Yum", MenuDepartment.KITCHEN, "120.00");
            Order order = orderService.create(new OrderCreateInput(), cashier.getId());
            orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
            assertThat(jobsFor(order.getId())).isEmpty();

            orderService.addGuestItems(
                    order.getId(), order.getGuestAccessToken().get(), List.of(new OrderItemInput(soup.getId(), 1), new OrderItemInput(kitchenItem.getId(), 2)), null);

            List<PrintJobEntity> afterGuest = jobsFor(order.getId());
            assertThat(afterGuest).hasSize(1);
            assertThat(decode(afterGuest.get(0))).contains("1x Tom Yum").contains("2x Caesar Salad").doesNotContain("1x Caesar Salad");
            Order open = orderService.getById(order.getId());
            assertThat(open.getStatus()).isEqualTo(com.sunsetbeach.model.OrderStatus.OPEN);
            assertThat(open.getItems()).extracting(i -> i.getSentAt().orElse(null) != null).containsExactly(false, true, true);

            Order sent = sendOrder(order.getId());

            List<PrintJobEntity> afterSend = jobsFor(order.getId());
            assertThat(afterSend).hasSize(2);
            PrintJobEntity waiters = afterSend.stream().filter(j -> !j.getId().equals(afterGuest.get(0).getId())).findFirst().orElseThrow();
            assertThat(decode(waiters)).contains("1x Caesar Salad").doesNotContain("Tom Yum").doesNotContain("2x Caesar Salad");
            assertThat(sent.getItems()).allSatisfy(i -> assertThat(i.getSentAt().orElse(null)).isNotNull());
            assertThat(sent.getTotal()).isEqualTo("420.00");
        }
    }

    /** With no printer the guest is told to tell somebody: the kitchen has no paper and no screen of its own. */
    @Test
    void aGuestsRoundWithNoPrinter_tellsTheGuest() {
        Order order = orderService.create(new OrderCreateInput(), cashier.getId());

        com.sunsetbeach.model.GuestOrderView view = orderService.addGuestItems(
                order.getId(), order.getGuestAccessToken().get(), List.of(new OrderItemInput(kitchenItem.getId(), 1)), null);

        assertThat(view.getStaffNotice()).contains("tell a member of staff");
        assertThat(orderService.getGuestOrderView(order.getId(), order.getGuestAccessToken().get()).getStaffNotice()).isNull();
    }

    /** The menu price changed between two taps: the second portion is sold at the new price, the first stays as agreed. */
    @Test
    void aPriceChangedWhileOrdering_startsALineOfItsOwn() {
        Order order = orderService.create(new OrderCreateInput(), cashier.getId());
        orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));
        kitchenItem.setPrice(new BigDecimal("130.00"));
        menuItemRepository.saveAndFlush(kitchenItem);

        Order changed = orderService.addItems(order.getId(), List.of(new OrderItemInput(kitchenItem.getId(), 1)));

        assertThat(changed.getItems()).extracting(i -> i.getUnitPrice()).containsExactly("100.00", "130.00");
        assertThat(changed.getTotal()).isEqualTo("230.00");
    }

    /** English prints the same under any code page; only the letters in question show whether it is the right one. */
    @Test
    void theTestPage_printsTheLettersThePrinterIsSetUpFor() throws IOException {
        try (FakePrinter fake = new FakePrinter()) {
            PrinterEntity printer = persistPrinter(PrinterDepartment.KITCHEN, fake.port());
            printerService.testPrint(printer.getId());
            assertThat(decode(lastTestPage(printer))).contains("crème brûlée").contains("TIS620");

            printer.setCodepage(PrinterCodepage.TIS620);
            printerRepository.saveAndFlush(printer);
            printerService.testPrint(printer.getId());
            assertThat(printJobRepository.findAll().stream().filter(j -> j.getPrinterId().equals(printer.getId()))
                    .map(j -> new String(j.getPayload(), PrinterCodepages.charset(PrinterCodepage.TIS620))))
                    .anySatisfy(t -> assertThat(t).contains("ผัดไทย ต้มยำกุ้ง"));
        }
    }

    private PrintJobEntity lastTestPage(PrinterEntity printer) {
        return printJobRepository.findAll().stream().filter(j -> j.getPrinterId().equals(printer.getId())).findFirst().orElseThrow();
    }

    @Test
    void aPrinterOutsideTheHotelNetwork_isRefusedOnItsAddress() {
        for (String host : new String[] {"8.8.8.8", "169.254.169.254"}) {
            assertThatThrownBy(() -> printerService.create(new PrinterInput("Elsewhere", PrinterDepartment.BAR, host).isActive(false)))
                    .isInstanceOf(com.sunsetbeach.error.ValidationException.class)
                    .hasMessageContaining("hotel network");
        }
    }
}
