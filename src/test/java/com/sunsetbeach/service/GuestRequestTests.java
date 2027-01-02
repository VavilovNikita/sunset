package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.OrderEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingCreateInput;
import com.sunsetbeach.model.GuestOrderView;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.OrderItemInput;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.GuestRequestRepository;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.OrderRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import java.math.BigDecimal;
import java.time.Clock;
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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * A guest's request sent twice with one {@code Idempotency-Key} is carried out once. Not {@code @Transactional}: the
 * claim and the work commit together, and the races need real transactions.
 */
@SpringBootTest
class GuestRequestTests extends AbstractIntegrationTest {

    private static final String EMAIL = "repeat@example.com";

    @Autowired private com.sunsetbeach.repository.GuestAccountRepository accounts;
    private final List<String> madeAccounts = new java.util.ArrayList<>();
    @Autowired private BookingService bookingService;
    @Autowired private RoomServiceOrderingService roomService;
    @Autowired private OrderService orderService;
    @Autowired private BookingRepository bookings;
    @Autowired private OrderRepository orders;
    @Autowired private RoomRepository rooms;
    @Autowired private RoomUnitRepository units;
    @Autowired private MenuItemRepository menu;
    @Autowired private GuestRequestRepository requests;
    @Autowired private Clock clock;
    @MockitoBean private EmailService emailService;

    private RoomEntity room;
    private MenuItemEntity soup;

    @BeforeEach
    void setUp() {
        room = new RoomEntity();
        room.setName("Repeat Room " + UUID.randomUUID());
        room.setDescription("Room used only by GuestRequestTests");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("1000.00"));
        room = rooms.saveAndFlush(room);
        addUnit();

        soup = new MenuItemEntity();
        soup.setName("Repeat Soup");
        soup.setDescription("test item");
        soup.setCategory("Test");
        soup.setDepartment(MenuDepartment.KITCHEN);
        soup.setPrice(new BigDecimal("120.00"));
        soup.setAvailable(true);
        soup = menu.saveAndFlush(soup);
    }

    @AfterEach
    void cleanUp() {
        for (BookingEntity booking : bookingsOfRoom()) {
            ordersOf(booking.getId()).forEach(o -> orders.deleteById(o.getId()));
            bookings.deleteById(booking.getId());
        }
        units.findByRoomId(room.getId()).forEach(u -> units.deleteById(u.getId()));
        rooms.deleteById(room.getId());
        menu.deleteById(soup.getId());
        madeAccounts.forEach(accounts::deleteById);
    }

    private String account(String email) {
        return accounts.findByEmail(email).orElseGet(() -> {
            com.sunsetbeach.entity.GuestAccountEntity account = new com.sunsetbeach.entity.GuestAccountEntity();
            account.setEmail(email);
            account.setName("Web Guest");
            account.setPasswordHash("irrelevant-for-this-test");
            madeAccounts.add(accounts.saveAndFlush(account).getId());
            return account;
        }).getId();
    }

    private void addUnit() {
        RoomUnitEntity unit = new RoomUnitEntity();
        unit.setRoomId(room.getId());
        unit.setLabel("RQ" + UUID.randomUUID());
        unit.setActive(true);
        units.saveAndFlush(unit);
    }

    private List<BookingEntity> bookingsOfRoom() {
        return bookings.findAll().stream().filter(b -> room.getId().equals(b.getRoomId())).toList();
    }

    private List<OrderEntity> ordersOf(String bookingId) {
        return orders.findAll().stream().filter(o -> bookingId.equals(o.getBookingId())).toList();
    }

    private BookingCreateInput input(int adults) {
        LocalDate today = LocalDate.now(clock);
        return new BookingCreateInput(room.getId(), "Web Guest", EMAIL, "+66800000000", today.plusDays(10).toString(), today.plusDays(12).toString(), adults);
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private String guestInTheHouse() {
        LocalDate today = LocalDate.now(clock);
        Booking booking = bookingService.createBooking(new BookingCreateInput(
                room.getId(), "Web Guest", EMAIL, "+66800000000", today.toString(), today.plusDays(2).toString(), 1));
        BookingEntity entity = bookings.findById(booking.getId()).orElseThrow();
        entity.setOccupancyStatus(OccupancyStatus.CHECKED_IN);
        bookings.saveAndFlush(entity);
        return booking.getId();
    }

    private List<OrderItemInput> soups(int quantity) {
        return List.of(new OrderItemInput(soup.getId(), quantity));
    }

    private static <T> List<T> together(Callable<T> work) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<T>> running = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                running.add(pool.submit(() -> {
                    start.await();
                    return work.call();
                }));
            }
            List<T> answers = new ArrayList<>();
            for (Future<T> f : running) {
                answers.add(f.get());
            }
            return answers;
        } finally {
            pool.shutdownNow();
        }
    }

    /** A confirmation answers a website request once: not a second time, and not when Room paid goes back to Confirmed. */
    @Test
    void confirmingAWebsiteRequest_writesToTheGuestOnce() {
        String id = bookingService.createBooking(input(1), null).getId();
        var confirmed = new com.sunsetbeach.model.BookingStatusInput().status(com.sunsetbeach.model.BookingStatus.CONFIRMED);
        bookingService.updateStatus(id, confirmed);
        bookingService.updateStatus(id, confirmed);

        verify(emailService, times(1)).sendGuestStatusEmail(any(), any());
    }

    @Test
    void aRepeatedBooking_isTheSameBooking_andOneEmail() {
        addUnit(); // a second room free, so nothing but the key stops a second booking
        String key = key();

        Booking first = bookingService.createBooking(input(1), key);
        BookingEntity noted = bookings.findById(first.getId()).orElseThrow();
        noted.setNotes("staff only");
        bookings.saveAndFlush(noted);
        Booking again = bookingService.createBooking(input(1), key);

        assertThat(again.getId()).isEqualTo(first.getId());
        assertThat(again.getNotes().orElse(null)).isNull();
        assertThat(bookingsOfRoom()).hasSize(1);
        verify(emailService, times(1)).sendNewBookingEmail(any(), any());
    }

    @Test
    void twoCopiesAtOnce_makeOneBooking_andBothGetIt() throws Exception {
        addUnit();
        for (int round = 0; round < 5; round++) {
            String key = key();
            int before = bookingsOfRoom().size();
            LocalDate in = LocalDate.now(clock).plusDays(20 + round * 3L);
            BookingCreateInput body = new BookingCreateInput(room.getId(), "Web Guest", EMAIL, "+66800000000", in.toString(), in.plusDays(1).toString(), 1);

            List<Booking> answers = together(() -> bookingService.createBooking(body, key));

            assertThat(answers.get(0).getId()).isEqualTo(answers.get(1).getId());
            assertThat(bookingsOfRoom()).hasSize(before + 1);
        }
    }

    @Test
    void aRefusedBooking_keepsNoKey_andTheKeyIsNotForAnotherRequest() {
        String key = key();
        bookingService.createBooking(input(1)); // the only room is taken
        assertThatThrownBy(() -> bookingService.createBooking(input(1), key)).isInstanceOf(ConflictException.class);
        assertThat(requests.findById(key)).isEmpty();

        addUnit();
        bookingService.createBooking(input(1), key);
        assertThatThrownBy(() -> bookingService.createBooking(input(2), key)).isInstanceOf(ConflictException.class);
        assertThat(bookingsOfRoom()).hasSize(2);
    }

    @Test
    void withoutAKey_everyBookingIsANewOne() {
        addUnit();
        bookingService.createBooking(input(1));
        bookingService.createBooking(input(1));
        assertThat(bookingsOfRoom()).hasSize(2);
    }

    @Test
    void twoCopiesOfARoomServiceOrder_makeOneOrder_andOneLine() throws Exception {
        String bookingId = guestInTheHouse();
        String me = account(EMAIL);
        String key = key();

        List<GuestOrderView> answers = together(() -> roomService.submit(me, bookingId, soups(1), key));

        assertThat(answers.get(0).getId()).isEqualTo(answers.get(1).getId());
        assertThat(ordersOf(bookingId)).hasSize(1);

        String more = key();
        List<GuestOrderView> added = together(() -> roomService.addItems(me, answers.get(0).getId(), soups(2), more));
        assertThat(added).allSatisfy(v -> assertThat(v.getTotal()).isEqualTo("360.00"));

        // The key only spares the work; whose order it is is still checked.
        assertThatThrownBy(() -> roomService.addItems(account("other@example.com"), answers.get(0).getId(), soups(2), more)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> roomService.addItems(account(EMAIL), answers.get(0).getId(), soups(3), more)).isInstanceOf(ConflictException.class);
    }

    @Test
    void twoCopiesFromATableQrCode_addTheLineOnce() throws Exception {
        String bookingId = guestInTheHouse();
        String orderId = roomService.submit(account(EMAIL), bookingId, soups(1), null).getId();
        String token = orders.findById(orderId).orElseThrow().getGuestAccessToken();
        String key = key();

        List<GuestOrderView> answers = together(() -> orderService.addGuestItems(orderId, token, soups(1), key));

        assertThat(answers).allSatisfy(v -> assertThat(v.getTotal()).isEqualTo("240.00"));
    }
}
