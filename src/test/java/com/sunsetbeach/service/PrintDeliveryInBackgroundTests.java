package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.PrintJobEntity;
import com.sunsetbeach.entity.PrinterEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.Order;
import com.sunsetbeach.model.OrderCreateInput;
import com.sunsetbeach.model.OrderItemInput;
import com.sunsetbeach.model.OrderStatus;
import com.sunsetbeach.model.OrderUpdateInput;
import com.sunsetbeach.model.PrintDocumentType;
import com.sunsetbeach.model.PrintJobStatus;
import com.sunsetbeach.model.PrinterDepartment;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.PrintJobRepository;
import com.sunsetbeach.repository.PrinterRepository;
import com.sunsetbeach.repository.UserRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * A slow or unreachable printer never holds up the POS action that queued the print. Sending an
 * order used to attempt delivery inside the request, so with a dead printer every send, void and
 * close waited out the 2-second connect timeout. Here the printer takes 3 seconds per send: the
 * send must come back well before that, and the ticket must still reach the printer afterwards.
 *
 * <p>No {@code @Transactional} on the class: delivery starts after the operation's transaction
 * commits, which a rolled-back test transaction never does. Rows are removed in {@code @AfterEach}.
 */
@SpringBootTest
class PrintDeliveryInBackgroundTests extends AbstractIntegrationTest {

    private static final Duration SLOW_PRINTER = Duration.ofSeconds(3);

    @MockitoBean
    private PrinterClient printerClient;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        // The sweep runs when the test calls it, not beside it.
        registry.add("app.printing.retry-interval-ms", () -> "3600000");
    }

    @Autowired
    private PrintService printService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private PrinterRepository printerRepository;

    @Autowired
    private PrintJobRepository printJobRepository;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UserEntity waiter;
    private MenuItemEntity kitchenItem;
    private PrinterEntity createdPrinter;
    private String orderId;

    @BeforeEach
    void setUp() throws Exception {
        doAnswer(invocation -> {
            Thread.sleep(SLOW_PRINTER.toMillis());
            return null;
        }).when(printerClient).send(anyString(), anyInt(), any());

        UserEntity user = new UserEntity();
        user.setEmail("waiter-" + UUID.randomUUID() + "@example.com");
        user.setName(user.getEmail());
        user.setPasswordHash("irrelevant-for-this-test");
        user.setRole(Role.WAITER);
        waiter = userRepository.saveAndFlush(user);

        MenuItemEntity item = new MenuItemEntity();
        item.setName("Pad Thai " + UUID.randomUUID());
        item.setDescription("test item");
        item.setCategory("Test");
        item.setDepartment(MenuDepartment.KITCHEN);
        item.setPrice(new BigDecimal("150.00"));
        item.setAvailable(true);
        kitchenItem = menuItemRepository.saveAndFlush(item);

        // One active printer per department is allowed; the client is mocked, so an existing one
        // serves just as well and is left alone.
        if (printerRepository.findByDepartmentAndIsActiveTrue(PrinterDepartment.KITCHEN).isEmpty()) {
            PrinterEntity printer = new PrinterEntity();
            printer.setName("Background delivery test printer");
            printer.setDepartment(PrinterDepartment.KITCHEN);
            printer.setHost("127.0.0.1");
            printer.setPort(9100);
            printer.setActive(true);
            createdPrinter = printerRepository.saveAndFlush(printer);
        }
    }

    @AfterEach
    void cleanUp() {
        if (orderId != null) {
            jdbcTemplate.update("DELETE FROM \"PrintJob\" WHERE summary LIKE ?", "%Order #" + orderNumber() + "%");
            jdbcTemplate.update("DELETE FROM \"OrderItem\" WHERE \"orderId\" = ?", orderId);
            jdbcTemplate.update("DELETE FROM \"Order\" WHERE id = ?", orderId);
        }
        menuItemRepository.deleteById(kitchenItem.getId());
        userRepository.deleteById(waiter.getId());
        if (createdPrinter != null) {
            printerRepository.deleteById(createdPrinter.getId());
        }
    }

    /** Pressing Retry on a job that is still being tried must not take it out of the queue that would have printed it. */
    @Test
    void aFailedManualRetry_ofAWaitingJob_leavesItWaiting() throws Exception {
        PrinterEntity silent = persistSparePrinter("10.255.255.3");
        try {
            String job = persistPendingJob(silent, "manual retry");
            doThrow(new PrinterClient.PrinterUnreachableException(new IOException("Connect timed out")))
                    .when(printerClient).send(eq(silent.getHost()), anyInt(), any());

            printService.retryManually(printJobRepository.findById(job).orElseThrow(), silent);

            PrintJobEntity after = printJobRepository.findById(job).orElseThrow();
            assertThat(after.getStatus()).isEqualTo(PrintJobStatus.PENDING);
            assertThat(after.getLastError()).isEqualTo("Connect timed out");
        } finally {
            jdbcTemplate.update("DELETE FROM \"PrintJob\" WHERE \"printerId\" = ?", silent.getId());
            jdbcTemplate.update("DELETE FROM \"Printer\" WHERE id = ?", silent.getId());
        }
    }

    @Test
    void sendingAnOrderDoesNotWaitForTheKitchenPrinter_butTheTicketStillPrints() throws Exception {
        Order order = orderService.create(new OrderCreateInput(), waiter.getId());
        orderId = order.getId();
        orderService.addItems(orderId, List.of(new OrderItemInput(kitchenItem.getId(), 1)));

        long started = System.nanoTime();
        Order sent = orderService.update(orderId, new OrderUpdateInput().status(OrderStatus.SENT));
        Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        assertThat(sent.getStatus()).isEqualTo(OrderStatus.SENT);
        assertThat(elapsed).isLessThan(SLOW_PRINTER.dividedBy(3));

        PrintJobEntity job = awaitTicket(job0 -> job0.getStatus() == PrintJobStatus.SENT, Duration.ofSeconds(15));
        assertThat(job.getAttempts()).isEqualTo(1);
    }

    @Test
    void theRetrySweep_savesEachOutcomeAtOnce_andAsksASilentPrinterOnce() throws Exception {
        PrinterEntity silent = persistSparePrinter("10.255.255.1");
        PrinterEntity working = persistSparePrinter("10.255.255.2");
        try {
            String silentFirst = persistPendingJob(silent, "sweep 1");
            String workingFirst = persistPendingJob(working, "sweep 2");
            String silentSecond = persistPendingJob(silent, "sweep 3");
            String workingSecond = persistPendingJob(working, "sweep 4");
            List<String> sentBeforeTheLastSend = new ArrayList<>();
            doThrow(new PrinterClient.PrinterUnreachableException(new IOException("Connect timed out")))
                    .when(printerClient).send(eq(silent.getHost()), anyInt(), any());
            doAnswer(invocation -> {
                // Another connection's view: what a restart at this moment would find in the database.
                sentBeforeTheLastSend.addAll(CompletableFuture.supplyAsync(() -> jdbcTemplate.queryForList(
                                "SELECT id FROM \"PrintJob\" WHERE \"printerId\" = ? AND status = 'SENT'", String.class, working.getId()))
                        .get(5, TimeUnit.SECONDS));
                return null;
            }).when(printerClient).send(eq(working.getHost()), anyInt(), any());

            printService.retryPendingJobs();

            assertThat(sentBeforeTheLastSend).containsExactly(workingFirst);
            assertThat(printJobRepository.findById(workingSecond).orElseThrow().getStatus()).isEqualTo(PrintJobStatus.SENT);
            verify(printerClient, times(1)).send(eq(silent.getHost()), anyInt(), any());
            for (String id : List.of(silentFirst, silentSecond)) {
                PrintJobEntity job = printJobRepository.findById(id).orElseThrow();
                assertThat(job.getStatus()).isEqualTo(PrintJobStatus.PENDING);
                assertThat(job.getAttempts()).isEqualTo(1);
                assertThat(job.getLastError()).isEqualTo("Connect timed out");
            }
        } finally {
            for (PrinterEntity printer : List.of(silent, working)) {
                jdbcTemplate.update("DELETE FROM \"PrintJob\" WHERE \"printerId\" = ?", printer.getId());
                printerRepository.deleteById(printer.getId());
            }
        }
    }

    private PrinterEntity persistSparePrinter(String host) {
        PrinterEntity printer = new PrinterEntity();
        printer.setName("Retry sweep test " + host);
        printer.setDepartment(PrinterDepartment.BAR);
        printer.setHost(host);
        printer.setPort(9100);
        printer.setActive(false);
        return printerRepository.saveAndFlush(printer);
    }

    private String persistPendingJob(PrinterEntity printer, String summary) throws InterruptedException {
        PrintJobEntity job = new PrintJobEntity();
        job.setPrinterId(printer.getId());
        job.setDocumentType(PrintDocumentType.BAR_TICKET);
        job.setSummary(summary);
        job.setPayload(new byte[] {1});
        String id = printJobRepository.saveAndFlush(job).getId();
        Thread.sleep(5); // the sweep goes by createdAt
        return id;
    }

    private long orderNumber() {
        return orderService.getById(orderId).getNumber();
    }

    private PrintJobEntity awaitTicket(Predicate<PrintJobEntity> done, Duration timeout) throws InterruptedException {
        String label = "Order #" + orderNumber();
        long deadline = System.nanoTime() + timeout.toNanos();
        PrintJobEntity latest = null;
        while (System.nanoTime() < deadline) {
            latest = printJobRepository.findAll().stream()
                    .filter(j -> j.getSummary().contains(label))
                    .findFirst()
                    .orElse(null);
            if (latest != null && done.test(latest)) {
                return latest;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Ticket for " + label + " never reached the expected state; last seen: "
                + (latest == null ? "no job" : latest.getStatus() + " after " + latest.getAttempts() + " attempt(s)"));
    }
}
