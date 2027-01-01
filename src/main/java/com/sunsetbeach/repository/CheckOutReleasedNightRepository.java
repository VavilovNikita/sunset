package com.sunsetbeach.repository;

import com.sunsetbeach.entity.CheckOutReleasedNightEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CheckOutReleasedNightRepository extends JpaRepository<CheckOutReleasedNightEntity, String> {

    List<CheckOutReleasedNightEntity> findByBookingIdOrderByDateAsc(String bookingId);

    @Modifying
    @Query("DELETE FROM CheckOutReleasedNightEntity n WHERE n.bookingId = :bookingId")
    void deleteOfBooking(@org.springframework.data.repository.query.Param("bookingId") String bookingId);
}
