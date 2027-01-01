package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSource;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.repository.AuditLogRepository;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.RoomRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Not {@code @Transactional}: what is under test is that each booking is cancelled in a transaction of its own. */
@SpringBootTest
class BookingExpiryIsolationTests extends AbstractIntegrationTest {

    @Autowired private BookingExpiryService expiryService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private JdbcTemplate jdbc;
    @MockitoSpyBean private SpaBookingCancellationService spaCancellation;

    private RoomEntity room;

    private String staleBooking() {
        BookingEntity b = new BookingEntity();
        b.setChannel(BookingChannel.DIRECT);
        b.setRoomId(room.getId());
        b.setGuestName("Guest");
        b.setCheckIn(LocalDate.of(2031, 3, 1));
        b.setCheckOut(LocalDate.of(2031, 3, 2));
        b.setTotalPrice(new BigDecimal("1000.00"));
        b.setStatus(BookingStatus.NEW);
        b.setSource(BookingSource.PUBLIC);
        String id = bookingRepository.saveAndFlush(b).getId();
        jdbc.update("UPDATE \"Booking\" SET \"createdAt\" = '2020-01-06 03:00:00' WHERE id = ?", id);
        return id;
    }

    @AfterEach
    void cleanUp() {
        List<BookingEntity> mine = bookingRepository.findAll().stream().filter(b -> b.getRoomId().equals(room.getId())).toList();
        auditLogRepository.deleteAll(auditLogRepository.findAll().stream().filter(a -> mine.stream().anyMatch(b -> b.getId().equals(a.getEntityId()))).toList());
        bookingRepository.deleteAll(mine);
        roomRepository.deleteById(room.getId());
    }

    @Test
    void oneBookingThatCannotBeCancelled_doesNotStopTheOthers() {
        RoomEntity r = new RoomEntity();
        r.setName("Expiry Isolation " + UUID.randomUUID());
        r.setDescription("Used only by BookingExpiryIsolationTests");
        r.setCapacity(2);
        r.setBasePrice(new BigDecimal("1000.00"));
        room = roomRepository.saveAndFlush(r);
        String first = staleBooking();
        String broken = staleBooking();
        String last = staleBooking();
        doThrow(new IllegalStateException("broken on purpose")).when(spaCancellation).onBookingCancelled(argThat(b -> b != null && broken.equals(b.getId())));

        expiryService.sweepUnconfirmedPublicBookings();

        assertThat(bookingRepository.findById(first).orElseThrow().getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(bookingRepository.findById(broken).orElseThrow().getStatus()).isEqualTo(BookingStatus.NEW);
        assertThat(bookingRepository.findById(last).orElseThrow().getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(auditLogRepository.findAll().stream().filter(a -> broken.equals(a.getEntityId()))).as("no history of what did not happen").isEmpty();
    }
}
