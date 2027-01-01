package com.sunsetbeach.repository;

import com.sunsetbeach.entity.FolioPaymentEntity;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FolioPaymentRepository extends JpaRepository<FolioPaymentEntity, String> {

    List<FolioPaymentEntity> findByBookingIdOrderByCreatedAtAsc(String bookingId);

    /** Bulk counterpart of {@link #findByBookingIdOrderByCreatedAtAsc}, for {@code BookingFolioCalculator#breakdowns}. */
    List<FolioPaymentEntity> findByBookingIdIn(java.util.Collection<String> bookingIds);

    /** Taken at reception during this cash shift - see {@code ShiftService#folioTotals}. */
    boolean existsByCancelsPaymentId(String paymentId);

    List<FolioPaymentEntity> findByShiftIdOrderByCreatedAtAsc(String shiftId);

    /** GET /reports/revenue-export - {@code createdAt} is UTC wall-clock, so callers pass a UTC window. */
    List<FolioPaymentEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(LocalDateTime from, LocalDateTime toExclusive);
}
