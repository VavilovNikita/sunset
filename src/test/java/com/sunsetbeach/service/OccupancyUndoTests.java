package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.BookingStatusInput;
import com.sunsetbeach.model.CheckOutInput;
import com.sunsetbeach.model.FolioPaymentInput;
import com.sunsetbeach.model.FolioPaymentMethod;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.OccupancyUndo;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.support.FixedHotelClockConfig;
import java.math.BigDecimal;
import java.time.LocalDate;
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
import org.springframework.transaction.annotation.Transactional;

/** Undoing a check-in or a check-out pressed on the wrong guest, the same day only. "Today" is 2034-03-10. */
@SpringBootTest
@Import(FixedHotelClockConfig.class)
@Transactional
class OccupancyUndoTests extends AbstractIntegrationTest {

    private static final LocalDate TODAY = LocalDate.parse("2034-03-10");

    @Autowired private BookingService bookingService;
    @Autowired private BookingOccupancyService occupancyService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private RoomEntity room;
    private RoomUnitEntity unit;
    private RoomUnitEntity otherUnit;
    private final List<String> made = new java.util.ArrayList<>();

    @BeforeEach
    void setUp() {
        UserEntity user = new UserEntity();
        user.setEmail("undo-" + UUID.randomUUID() + "@example.com");
        user.setName("Undo Manager");
        user.setPasswordHash("irrelevant");
        user.setRole(Role.MANAGER);
        userRepository.saveAndFlush(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new StaffPrincipal(user.getId(), user.getEmail(), Role.MANAGER), null, List.of()));
        room = new RoomEntity();
        room.setName("Undo Room " + UUID.randomUUID());
        room.setDescription("Used only by OccupancyUndoTests");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("3500.00"));
        room = roomRepository.saveAndFlush(room);
        unit = newUnit();
        otherUnit = newUnit();
    }

    @AfterEach
    void forgetTheAudit() {
        SecurityContextHolder.clearContext();
        // Written in transactions of their own, so the rollback leaves them.
        new org.springframework.transaction.support.TransactionTemplate(
                txManager, new org.springframework.transaction.support.DefaultTransactionDefinition(
                        org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW))
                .executeWithoutResult(s -> made.forEach(id -> jdbc.update("DELETE FROM \"AuditLog\" WHERE \"entityId\" = ?", id)));
    }

    @Autowired private org.springframework.transaction.PlatformTransactionManager txManager;

    private RoomUnitEntity newUnit() {
        RoomUnitEntity u = new RoomUnitEntity();
        u.setRoomId(room.getId());
        u.setLabel("Undo-" + UUID.randomUUID().toString().substring(0, 8));
        u.setActive(true);
        return roomUnitRepository.saveAndFlush(u);
    }

    private String stay(RoomUnitEntity in, LocalDate checkIn, LocalDate checkOut, String agreedTotal) {
        StaffBookingCreateInput input = new StaffBookingCreateInput(
                room.getId(), "Undo Guest", checkIn.toString(), checkOut.toString(), BookingChannel.WALK_IN, 1);
        if (agreedTotal != null) {
            input.agreedTotal(agreedTotal);
        }
        String id = bookingService.createStaffBooking(input).getId();
        made.add(id);
        bookingService.assignRoomUnit(id, new RoomUnitAssignmentInput().roomUnitId(in.getId()));
        return id;
    }

    private String checkedIn(RoomUnitEntity in, LocalDate checkIn, LocalDate checkOut, String agreedTotal) {
        String id = stay(in, checkIn, checkOut, agreedTotal);
        occupancyService.checkIn(id);
        return id;
    }

    private static CheckOutInput shorten(boolean charge) {
        return new CheckOutInput().shortenStay(true).chargeUnusedNights(charge);
    }

    @Test
    void aCheckInMadeByMistake_isUndone_andCanBeMadeAgain() {
        String id = checkedIn(unit, TODAY, TODAY.plusDays(2), null);
        assertThat(bookingService.getById(id).getOccupancyUndo()).isEqualTo(OccupancyUndo.IN);

        Booking back = occupancyService.undoCheckIn(id);

        assertThat(back.getOccupancyStatus()).isEqualTo(OccupancyStatus.EXPECTED);
        assertThat(back.getOccupancyUndo()).isNull();
        assertThat(back.getBalanceDue()).isEqualTo("7000.00");
        assertThat(occupancyService.checkIn(id).getBooking().getOccupancyStatus()).isEqualTo(OccupancyStatus.CHECKED_IN);
    }

    @Test
    void theNextDay_neitherIsOfferedNorDone() {
        String in = checkedIn(unit, TODAY.minusDays(1), TODAY.plusDays(2), null);
        bookingRepository.findById(in).orElseThrow().setCheckedInAt(TODAY.minusDays(1).atTime(16, 59)); // 23:59 in Bangkok
        assertThat(bookingService.getById(in).getOccupancyUndo()).isNull();
        assertThatThrownBy(() -> occupancyService.undoCheckIn(in)).isInstanceOf(ConflictException.class).hasMessageContaining("same day");

        String out = checkedIn(otherUnit, TODAY.minusDays(1), TODAY, null);
        occupancyService.checkOut(out, null);
        assertThat(bookingService.getById(out).getOccupancyUndo()).isEqualTo(OccupancyUndo.OUT);
        bookingRepository.findById(out).orElseThrow().setCheckedOutAt(TODAY.minusDays(1).atTime(16, 59));
        assertThatThrownBy(() -> occupancyService.undoCheckOut(out)).isInstanceOf(ConflictException.class).hasMessageContaining("same day");
    }

    /** The price was agreed below the rate plan (6,000 for three nights, not 10,500): the nights come back at it, and the fee goes. */
    @Test
    void anEarlyCheckOut_undone_givesTheNightsBackAtTheAgreedPrice() {
        for (boolean charged : new boolean[] {false, true}) {
            String id = checkedIn(charged ? otherUnit : unit, TODAY.minusDays(1), TODAY.plusDays(2), "6000");
            occupancyService.checkOut(id, shorten(charged));
            assertThat(bookingService.getById(id).getCheckOut()).isEqualTo(TODAY.toString());

            Booking back = occupancyService.undoCheckOut(id);

            assertThat(back.getOccupancyStatus()).isEqualTo(OccupancyStatus.CHECKED_IN);
            assertThat(back.getCheckOut()).isEqualTo(TODAY.plusDays(2).toString());
            assertThat(back.getTotalPrice()).isEqualTo("6000.00");
            assertThat(back.getEarlyDepartureFee()).isEqualTo("0.00");
            assertThat(back.getSegments()).singleElement();
            assertThat(bookingService.getFolio(id).getBalanceDue()).isEqualTo("6000.00");
        }
    }

    @Test
    void aPlannedMoveDroppedByTheCheckOut_comesBackWithIt() {
        String id = checkedIn(unit, TODAY.minusDays(1), TODAY.plusDays(3), null);
        bookingService.relocate(id, new RelocationInput(TODAY.plusDays(1).toString(), room.getId()).roomUnitId(otherUnit.getId()));
        occupancyService.checkOut(id, shorten(false));
        assertThat(bookingService.getById(id).getSegments()).hasSize(1);

        Booking back = occupancyService.undoCheckOut(id);

        assertThat(back.getSegments()).extracting(s -> s.getCheckIn() + " " + s.getCheckOut() + " " + s.getRoomUnitId().orElse(null))
                .containsExactly(
                        TODAY.minusDays(1) + " " + TODAY.plusDays(1) + " " + unit.getId(),
                        TODAY.plusDays(1) + " " + TODAY.plusDays(3) + " " + otherUnit.getId());
        assertThat(back.getTotalPrice()).isEqualTo("14000.00");
    }

    /** Room paid: the check-out settled it at the shorter price; the full price comes back covered by the same money. */
    @Test
    void aPaidStay_isPaidAgainAfterTheUndo_andTheLedgerHoldsTheFullPriceOnce() {
        String id = checkedIn(unit, TODAY.minusDays(1), TODAY.plusDays(2), null);
        bookingService.updateStatus(id, new BookingStatusInput().status(BookingStatus.PAID)
                .payment(new FolioPaymentInput(FolioPaymentMethod.CARD, "10500.00")));
        occupancyService.checkOut(id, shorten(false));
        occupancyService.undoCheckOut(id);

        Booking back = bookingService.getById(id);
        assertThat(back.getStatus()).isEqualTo(BookingStatus.PAID);
        assertThat(back.getBalanceDue()).isEqualTo("0.00");
        assertThat(back.getCreditBalance()).isEqualTo("0.00");
        BigDecimal revenue = jdbc.queryForObject(
                "SELECT SUM(l.credit - l.debit) FROM \"JournalLine\" l JOIN \"JournalEntry\" e ON e.id = l.\"entryId\" "
                        + "WHERE e.\"sourceId\" = ? AND l.credit + l.debit <> 0 AND l.\"accountCode\" LIKE '4%'",
                BigDecimal.class, id);
        assertThat(revenue).isBetween(new BigDecimal("9812"), new BigDecimal("10500"));
    }

    @Test
    void nightsSoldMeanwhile_orARoomTakenMeanwhile_refuseTheUndo() {
        String id = checkedIn(unit, TODAY.minusDays(1), TODAY.plusDays(2), null);
        occupancyService.checkOut(id, shorten(false));
        stay(unit, TODAY.plusDays(1), TODAY.plusDays(2), null);

        assertThatThrownBy(() -> occupancyService.undoCheckOut(id)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("can't be undone").hasMessageContaining(unit.getLabel());
        assertThat(bookingService.getById(id).getOccupancyStatus()).isEqualTo(OccupancyStatus.CHECKED_OUT);

        String leaving = checkedIn(otherUnit, TODAY.minusDays(1), TODAY, null);
        occupancyService.checkOut(leaving, null);
        checkedIn(otherUnit, TODAY, TODAY.plusDays(1), null);
        assertThatThrownBy(() -> occupancyService.undoCheckOut(leaving)).isInstanceOf(ConflictException.class).hasMessageContaining("still occupied");
    }

    @Test
    void anOverdueGuest_isChargedTonightAgain() {
        String id = checkedIn(unit, TODAY.minusDays(1), TODAY, null);
        bookingRepository.findById(id).orElseThrow();
        jdbc.update("UPDATE \"Booking\" SET \"checkIn\" = ?, \"checkOut\" = ? WHERE id = ?", TODAY.minusDays(2), TODAY.minusDays(1), id);
        jdbc.update("UPDATE \"BookingSegment\" SET \"checkIn\" = ?, \"checkOut\" = ? WHERE \"bookingId\" = ?", TODAY.minusDays(2), TODAY.minusDays(1), id);
        entityManager.clear();
        String before = bookingService.getFolio(id).getBalanceDue();
        occupancyService.checkOut(id, null);
        assertThat(bookingService.getFolio(id).getBalanceDue()).isNotEqualTo(before);

        occupancyService.undoCheckOut(id);

        assertThat(bookingService.getFolio(id).getBalanceDue()).isEqualTo(before);
    }

    @Autowired private jakarta.persistence.EntityManager entityManager;

    @Test
    void theGuestsDetails_areCorrected_andTheHistoryNeverQuotesTheContacts() {
        String id = stay(unit, TODAY, TODAY.plusDays(1), null);
        bookingService.updateStatus(id, new BookingStatusInput().guestEmail("old@example.com"));
        Booking fixed = bookingService.updateStatus(id, new BookingStatusInput().guestName("Right Name").guestEmail(null).guestPhone("+66800000009"));

        assertThat(fixed.getGuestName()).isEqualTo("Right Name");
        assertThat(fixed.getGuestEmail()).isNull();
        assertThat(fixed.getGuestPhone()).isEqualTo("+66800000009");
        List<String> history = jdbc.queryForList("SELECT summary FROM \"AuditLog\" WHERE \"entityId\" = ?", String.class, id);
        assertThat(history).anyMatch(s -> s.contains("uest name changed from Undo Guest to Right Name; guest email changed; guest phone changed"))
                .noneMatch(s -> s.contains("old@example.com") || s.contains("+668"));
    }
}
