package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.sun.net.httpserver.HttpServer;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.repository.GuestRepository;
import com.sunsetbeach.repository.UserRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The mail provider is somebody else's server: one that hangs used to hold the booking's transaction, and with it a
 * database connection, until it answered. Against a local server standing in for it.
 */
class EmailServiceDeliveryTests {

    private static final Duration READ_TIMEOUT = Duration.ofMillis(600);

    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
    private final CountDownLatch release = new CountDownLatch(1);
    private volatile boolean hangs;
    private volatile int answer = 200;

    private HttpServer provider;
    private UserRepository users;
    private EmailService email;

    @BeforeEach
    void setUp() throws IOException {
        provider = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        provider.createContext("/emails", exchange -> {
            received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (hangs) {
                try {
                    release.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            exchange.sendResponseHeaders(answer, -1);
            exchange.close();
        });
        provider.start();
        users = mock(UserRepository.class);
        email = new EmailService(
                users, mock(GuestRepository.class), "test-key", "Hotel <hotel@example.com>", "https://hotel.example",
                "http://127.0.0.1:" + provider.getAddress().getPort(), 500, (int) READ_TIMEOUT.toMillis());
    }

    @AfterEach
    void tearDown() {
        release.countDown();
        provider.stop(0);
        email.finishQueued();
    }

    @Test
    void aProviderThatHangs_doesNotHoldTheOperation() {
        hangs = true;

        long started = System.nanoTime();
        inTransaction().executeWithoutResult(status -> email.sendGuestStatusEmail(confirmed(), room()));

        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(READ_TIMEOUT.dividedBy(2));
    }

    @Test
    void theGuestIsToldOnlyAfterTheCommit_andNeverOfARolledBackChange() throws InterruptedException {
        inTransaction().executeWithoutResult(status -> {
            email.sendGuestStatusEmail(confirmed(), room());
            assertThat(pollQuietly(200)).isNull();
        });
        assertThat(received.poll(5, TimeUnit.SECONDS)).contains("Your booking is confirmed");

        assertThatThrownBy(() -> inTransaction().executeWithoutResult(status -> {
                    email.sendGuestStatusEmail(confirmed(), room());
                    throw new IllegalStateException("rolled back");
                }))
                .hasMessage("rolled back");
        assertThat(pollQuietly(300)).isNull();
    }

    @Test
    void officeEmails_goToActiveAccountsOnly() throws InterruptedException {
        when(users.findByRoleIn(anyCollection()))
                .thenReturn(List.of(user("manager@example.com", true), user("left@example.com", false), user(null, true)));

        email.sendNewBookingEmail(confirmed(), room());
        assertThat(received.poll(5, TimeUnit.SECONDS)).contains("manager@example.com").doesNotContain("left@example.com");

        email.sendBookingExpiringReminderDigestEmail(List.of(confirmed()), Map.of());
        assertThat(received.poll(5, TimeUnit.SECONDS)).contains("manager@example.com").doesNotContain("left@example.com");
    }

    @Test
    void theExpiryReminder_saysWhetherItWentOut() {
        when(users.findByRoleIn(anyCollection())).thenReturn(List.of(user("manager@example.com", true)));
        List<BookingEntity> bookings = List.of(confirmed());

        assertThat(email.sendBookingExpiringReminderDigestEmail(bookings, Map.of())).isTrue();

        answer = 500;
        assertThat(email.sendBookingExpiringReminderDigestEmail(bookings, Map.of())).isFalse();

        answer = 200;
        hangs = true;
        long started = System.nanoTime();
        assertThat(email.sendBookingExpiringReminderDigestEmail(bookings, Map.of())).isFalse();
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
    }

    private String pollQuietly(long millis) {
        try {
            return received.poll(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static BookingEntity confirmed() {
        BookingEntity booking = new BookingEntity();
        booking.setRoomId("room-1");
        booking.setGuestName("Ann");
        booking.setGuestEmail("ann@example.com");
        booking.setCheckIn(LocalDate.parse("2034-03-10"));
        booking.setCheckOut(LocalDate.parse("2034-03-12"));
        booking.setTotalPrice(new BigDecimal("7000.00"));
        booking.setStatus(BookingStatus.CONFIRMED);
        return booking;
    }

    private static RoomEntity room() {
        RoomEntity room = new RoomEntity();
        room.setName("Sea View");
        return room;
    }

    private static UserEntity user(String address, boolean active) {
        UserEntity user = new UserEntity();
        user.setEmail(address);
        user.setActive(active);
        return user;
    }

    /** Spring's own transaction callbacks without a database. */
    private static TransactionTemplate inTransaction() {
        return new TransactionTemplate(new AbstractPlatformTransactionManager() {
            @Override
            protected Object doGetTransaction() {
                return new Object();
            }

            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {}

            @Override
            protected void doCommit(DefaultTransactionStatus status) {}

            @Override
            protected void doRollback(DefaultTransactionStatus status) {}
        });
    }
}
