package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSource;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.model.BookingScheduleSeen;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.FolioPaymentInput;
import com.sunsetbeach.model.FolioPaymentMethod;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.RelocationUndoInput;
import com.sunsetbeach.model.RelocationUndoQuote;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.model.SwapSegmentRoomUnitInput;
import com.sunsetbeach.model.WebBookingRequest;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.support.FixedHotelClockConfig;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The desk working from a screen that may be behind: a schedule change that says what it saw, a refused room that names
 * who has it, the price of undoing a move, a no-show taken back, and the website's unanswered requests.
 * "Today" is 2034-03-10, a Friday.
 */
@SpringBootTest
@Import(FixedHotelClockConfig.class)
@Transactional
class FrontDeskRulesTests extends AbstractIntegrationTest {

    private static final LocalDate TODAY = LocalDate.parse("2034-03-10");

    @Autowired private BookingService bookingService;
    @Autowired private BookingOccupancyService occupancyService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager txManager;

    private RoomEntity room;
    private RoomUnitEntity unit;
    private RoomUnitEntity otherUnit;
    private final List<String> made = new ArrayList<>();

    @BeforeEach
    void setUp() {
        UserEntity user = new UserEntity();
        user.setEmail("desk-" + UUID.randomUUID() + "@example.com");
        user.setName("Desk Manager");
        user.setPasswordHash("irrelevant");
        user.setRole(Role.MANAGER);
        userRepository.saveAndFlush(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new StaffPrincipal(user.getId(), user.getEmail(), Role.MANAGER), null, List.of()));
        room = newRoom("3500.00");
        unit = newUnit(room);
        otherUnit = newUnit(room);
    }

    @AfterEach
    void forgetTheAudit() {
        SecurityContextHolder.clearContext();
        // Written in transactions of their own, so the rollback leaves them.
        new TransactionTemplate(txManager, new DefaultTransactionDefinition(TransactionDefinition.PROPAGATION_REQUIRES_NEW))
                .executeWithoutResult(s -> made.forEach(id -> jdbc.update("DELETE FROM \"AuditLog\" WHERE \"entityId\" = ?", id)));
    }

    private RoomEntity newRoom(String price) {
        RoomEntity r = new RoomEntity();
        r.setName("Desk Room " + UUID.randomUUID());
        r.setDescription("Used only by FrontDeskRulesTests");
        r.setCapacity(2);
        r.setBasePrice(new BigDecimal(price));
        return roomRepository.saveAndFlush(r);
    }

    private RoomUnitEntity newUnit(RoomEntity of) {
        RoomUnitEntity u = new RoomUnitEntity();
        u.setRoomId(of.getId());
        u.setLabel("Desk-" + UUID.randomUUID().toString().substring(0, 8));
        u.setActive(true);
        return roomUnitRepository.saveAndFlush(u);
    }

    private String stay(String guest, RoomUnitEntity in, LocalDate checkIn, LocalDate checkOut) {
        String id = bookingService.createStaffBooking(new StaffBookingCreateInput(
                room.getId(), guest, checkIn.toString(), checkOut.toString(), BookingChannel.WALK_IN, 1)).getId();
        made.add(id);
        bookingService.assignRoomUnit(id, new RoomUnitAssignmentInput().roomUnitId(in.getId()));
        return id;
    }

    private static BookingScheduleInput to(LocalDate checkIn, LocalDate checkOut, RoomUnitEntity in) {
        return new BookingScheduleInput(checkIn.toString(), checkOut.toString()).roomUnitId(in.getId());
    }

    private static BookingScheduleSeen seen(LocalDate checkIn, LocalDate checkOut, RoomUnitEntity in) {
        return new BookingScheduleSeen(checkIn.toString(), checkOut.toString()).roomUnitId(in.getId());
    }

    private int changes(String id) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM \"AuditLog\" WHERE \"entityId\" = ? AND action = 'BOOKING_SCHEDULE_CHANGED'", Integer.class, id);
    }

    @Test
    void aChangeFromAScreenThatIsBehind_isRefusedWithTheDatesAsTheyAre_andTheColleaguesChangeStays() {
        String id = stay("Stale", unit, TODAY.plusDays(5), TODAY.plusDays(7));
        BookingScheduleSeen asShown = seen(TODAY.plusDays(5), TODAY.plusDays(7), unit);
        bookingService.updateSchedule(id, to(TODAY.plusDays(10), TODAY.plusDays(12), unit)); // the colleague

        BookingScheduleInput mine = to(TODAY.plusDays(8), TODAY.plusDays(10), unit).expected(asShown);
        BookingScheduleQuote quote = bookingService.quoteSchedule(id, mine);
        assertThat(quote.getAvailable()).isFalse();
        assertThat(quote.getChangedMeanwhile()).isTrue();
        assertThat(quote.getReason().get()).contains("20 Mar 2034 to 22 Mar 2034", "room " + unit.getLabel());
        assertThatThrownBy(() -> bookingService.updateSchedule(id, mine))
                .isInstanceOf(ConflictException.class).hasMessageContaining("changed meanwhile").hasMessageContaining("20 Mar 2034 to 22 Mar 2034");

        // The room alone counts as well.
        assertThatThrownBy(() -> bookingService.updateSchedule(
                id, to(TODAY.plusDays(8), TODAY.plusDays(10), unit).expected(seen(TODAY.plusDays(10), TODAY.plusDays(12), otherUnit))))
                .isInstanceOf(ConflictException.class).hasMessageContaining("changed meanwhile");
        assertThat(bookingService.getById(id).getCheckIn()).isEqualTo(TODAY.plusDays(10).toString());

        // Up to date: applied. Nothing said about what was seen (SiteMinder, an early check-out): applied as before.
        bookingService.updateSchedule(id, to(TODAY.plusDays(8), TODAY.plusDays(10), unit)
                .expected(seen(TODAY.plusDays(10), TODAY.plusDays(12), unit)));
        assertThat(bookingService.getById(id).getCheckIn()).isEqualTo(TODAY.plusDays(8).toString());
    }

    @Test
    void theSameRequestAgain_afterItsAnswerWasLost_succeedsAndIsRecordedOnce() {
        String id = stay("Repeat", unit, TODAY.plusDays(5), TODAY.plusDays(7));
        BookingScheduleInput move = to(TODAY.plusDays(8), TODAY.plusDays(10), otherUnit)
                .expected(seen(TODAY.plusDays(5), TODAY.plusDays(7), unit));
        bookingService.updateSchedule(id, move);

        Booking again = bookingService.updateSchedule(id, move);

        assertThat(again.getCheckIn()).isEqualTo(TODAY.plusDays(8).toString());
        assertThat(changes(id)).isEqualTo(1);
        assertThat(bookingService.quoteSchedule(id, move).getAvailable()).isTrue();
    }

    /** A guest in the house: the change of room splits the stay at today, and the repeat must see it is done. */
    @Test
    void aRoomChangeOfAGuestInTheHouse_repeated_isDoneOnce() {
        String id = stay("House", unit, TODAY.minusDays(2), TODAY.plusDays(2));
        occupancyService.checkIn(id);
        bookingRepository.findById(id).orElseThrow().setCheckedInAt(TODAY.minusDays(2).atTime(8, 0));
        BookingScheduleInput move = to(TODAY.minusDays(2), TODAY.plusDays(2), otherUnit)
                .expected(seen(TODAY.minusDays(2), TODAY.plusDays(2), unit));
        assertThat(bookingService.updateSchedule(id, move).getSegments()).hasSize(2);
        assertThat(bookingService.updateSchedule(id, move).getSegments()).hasSize(2);
        assertThat(changes(id)).isEqualTo(1);
    }

    @Test
    void aRefusedSwap_namesTheGuestInTheWayAndTheirDates() {
        String longStay = stay("Long", unit, TODAY.plusDays(1), TODAY.plusDays(7));
        String shortStay = stay("Short", otherUnit, TODAY.plusDays(1), TODAY.plusDays(2));
        stay("Next Guest", otherUnit, TODAY.plusDays(2), TODAY.plusDays(4));
        String from = bookingService.getById(shortStay).getSegments().get(0).getId();
        String with = bookingService.getById(longStay).getSegments().get(0).getId();

        assertThatThrownBy(() -> bookingService.swapSegmentRoomUnit(shortStay, from, new SwapSegmentRoomUnitInput(with)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Room " + otherUnit.getLabel() + " is booked from 12 Mar 2034 to 14 Mar 2034 by Next Guest.");
    }

    @Test
    void thePriceOfUndoingAMove_isTheOneTheUndoThenCharges() {
        RoomEntity suite = newRoom("5000.00");
        RoomUnitEntity suiteUnit = newUnit(suite);
        String id = stay("Undo", unit, TODAY.plusDays(1), TODAY.plusDays(5));
        LocalDate split = TODAY.plusDays(3);
        bookingService.relocate(id, new RelocationInput(split.toString(), suite.getId()).roomUnitId(suiteUnit.getId()));
        bookingService.recordFolioPayment(id, new FolioPaymentInput(FolioPaymentMethod.CARD, "17000.00"));
        assertThat(bookingService.getById(id).getStatus()).isEqualTo(BookingStatus.PAID);
        room.setBasePrice(new BigDecimal("9000.00")); // dearer since: the nights come back at the price they were agreed at
        roomRepository.saveAndFlush(room);

        RelocationUndoQuote quote = bookingService.quoteUndoRelocation(id, new RelocationUndoInput(split.toString()));

        assertThat(quote.getCurrentTotalPrice()).isEqualTo("17000.00");
        assertThat(quote.getNewTotalPrice()).isEqualTo("14000.00");
        assertThat(quote.getPaidWarning()).isNotBlank();
        assertThat(bookingService.getById(id).getSegments()).hasSize(2);
        assertThat(bookingService.undoRelocation(id, new RelocationUndoInput(split.toString())).getTotalPrice()).isEqualTo("14000.00");
    }

    @Test
    void aNoShowIsTakenBack_whileTheStayIsNotOver() {
        String id = stay("Late Guest", unit, TODAY, TODAY.plusDays(2));
        assertThat(occupancyService.markNoShow(id).getBalanceDue()).isEqualTo("0.00");

        Booking back = occupancyService.undoNoShow(id);

        assertThat(back.getOccupancyStatus()).isEqualTo(OccupancyStatus.EXPECTED);
        assertThat(back.getBalanceDue()).isEqualTo("7000.00");
        assertThat(occupancyService.getTodayBoard().getArrivingToday()).extracting(e -> e.getBooking().getId()).contains(id);
        assertThatThrownBy(() -> occupancyService.undoNoShow(id)).isInstanceOf(ConflictException.class).hasMessageContaining("not marked");

        String over = stay("Past Guest", otherUnit, TODAY.minusDays(3), TODAY.minusDays(1));
        occupancyService.markNoShow(over);
        assertThatThrownBy(() -> occupancyService.undoNoShow(over)).isInstanceOf(ConflictException.class).hasMessageContaining("ended on");
    }

    /** Asked for on Friday: the weekend costs nothing, so the sweep's second business day is Tuesday (from 00:00 UTC). */
    @Test
    void webRequests_listOnlyUnansweredPublicOnes_oldestFirst_withTheSweepsDeadline() {
        String older = stay("Web Older", unit, TODAY.plusDays(20), TODAY.plusDays(21));
        String newer = stay("Web Newer", unit, TODAY.plusDays(30), TODAY.plusDays(31));
        String answered = stay("Web Answered", unit, TODAY.plusDays(40), TODAY.plusDays(41));
        String staff = stay("Staff Tentative", unit, TODAY.plusDays(50), TODAY.plusDays(51));
        for (String id : List.of(older, newer, answered)) {
            bookingRepository.findById(id).orElseThrow().setSource(BookingSource.PUBLIC);
        }
        for (String id : List.of(older, newer, staff)) {
            bookingRepository.findById(id).orElseThrow().setStatus(BookingStatus.NEW);
        }
        bookingRepository.findById(answered).orElseThrow().setStatus(BookingStatus.CONFIRMED);
        bookingRepository.flush();
        jdbc.update("UPDATE \"Booking\" SET \"createdAt\" = '2034-03-10 11:00' WHERE id = ?", newer);
        jdbc.update("UPDATE \"Booking\" SET \"createdAt\" = '2034-03-09 11:00' WHERE id = ?", older);
        entityManager.clear();

        List<WebBookingRequest> mine = occupancyService.getTodayBoard().getWebRequests().stream()
                .filter(r -> made.contains(r.getBookingId())).toList();

        assertThat(mine).extracting(WebBookingRequest::getBookingId).containsExactly(older, newer);
        assertThat(mine).extracting(r -> r.getCancelsAt().toString()).containsExactly("2034-03-13T00:00Z", "2034-03-14T00:00Z");
    }

    @Test
    void search_findsAPhoneHoweverItIsTyped_andANameInAnyOrderWithoutAccents() {
        String id = stay("Anna-Lena Müller", unit, TODAY.plusDays(5), TODAY.plusDays(6));
        BookingEntity booking = bookingRepository.findById(id).orElseThrow();
        booking.setGuestPhone("+66 81-733 4455");
        bookingRepository.saveAndFlush(booking);
        entityManager.clear();
        for (String typed : List.of("0817334455", "66 81 733 4455", "+66817334455", "081-733-4455", "0066817334455", "7334455",
                "müller anna", "muller  lena", "LENA")) {
            assertThat(found(typed)).as(typed).contains(id);
        }
        for (String typed : List.of("0817334456", "muller bert", "%", "_____")) {
            assertThat(found(typed)).as(typed).doesNotContain(id);
        }
    }

    private List<String> found(String typed) {
        return bookingService.search(typed, null, null, null, null, null, 0, 200).getItems().stream().map(Booking::getId).toList();
    }
}
