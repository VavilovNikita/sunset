package com.sunsetbeach.repository;

import com.sunsetbeach.entity.GuestRequestEntity;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuestRequestRepository extends JpaRepository<GuestRequestEntity, String> {

    /**
     * 1 when this request is the first with its key, 0 when the key is taken. A copy arriving while the first is still
     * running waits here for it to commit (then 0) or roll back (then 1).
     */
    @Modifying
    @Query(value = """
            INSERT INTO "GuestRequest" ("key", "fingerprint", "createdAt") VALUES (:key, :fingerprint, :createdAt)
            ON CONFLICT ("key") DO NOTHING
            """, nativeQuery = true)
    int claim(@Param("key") String key, @Param("fingerprint") String fingerprint, @Param("createdAt") LocalDateTime createdAt);

    @Modifying
    @Query(value = "UPDATE \"GuestRequest\" SET \"bookingId\" = :bookingId WHERE \"key\" = :key", nativeQuery = true)
    void setBooking(@Param("key") String key, @Param("bookingId") String bookingId);

    @Modifying
    @Query(value = "UPDATE \"GuestRequest\" SET \"orderId\" = :orderId WHERE \"key\" = :key", nativeQuery = true)
    void setOrder(@Param("key") String key, @Param("orderId") String orderId);
}
