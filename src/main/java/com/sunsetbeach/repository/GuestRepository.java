package com.sunsetbeach.repository;

import com.sunsetbeach.entity.GuestEntity;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuestRepository extends JpaRepository<GuestEntity, String>, JpaSpecificationExecutor<GuestEntity> {

    /** The two cards of a merge, locked in one order so two merges of the same pair can't deadlock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM GuestEntity g WHERE g.id IN :ids ORDER BY g.id")
    List<GuestEntity> findByIdsForUpdate(@Param("ids") Collection<String> ids);

    /** A merge: every booking of one card goes to the other. Native, so {@code Booking.updatedAt} stays - reports date a cancellation by it. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE \"Booking\" SET \"guestId\" = :toId WHERE \"guestId\" = :fromId", nativeQuery = true)
    int moveBookings(@Param("fromId") String fromId, @Param("toId") String toId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE \"GuestAccount\" SET \"guestId\" = :toId WHERE \"guestId\" = :fromId", nativeQuery = true)
    int moveAccount(@Param("fromId") String fromId, @Param("toId") String toId);

    /** One email of a type per booking is the table's own rule: a row the other card already has stays behind. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        UPDATE "GuestEmailLog" l SET "guestId" = :toId
        WHERE l."guestId" = :fromId
          AND NOT EXISTS (SELECT 1 FROM "GuestEmailLog" k
                          WHERE k."guestId" = :toId AND k."bookingId" = l."bookingId" AND k.type = l.type)
        """, nativeQuery = true)
    int moveEmailLog(@Param("fromId") String fromId, @Param("toId") String toId);

    /** Exact match on trimmed, lowercased email - {@code normalizedEmail} must already be both. Can return several rows: Guest.email has no unique constraint. */
    @Query("SELECT g FROM GuestEntity g WHERE LOWER(TRIM(g.email)) = :normalizedEmail")
    List<GuestEntity> findByNormalizedEmail(@Param("normalizedEmail") String normalizedEmail);

    /**
     * Transaction-scoped advisory lock on one normalized email - see
     * {@code GuestLinkService#findOrCreate} for why. Released automatically at commit/rollback.
     * Cast to text only because {@code pg_advisory_xact_lock} returns void, which Hibernate has no
     * JDBC mapping for.
     */
    @Query(value = "SELECT CAST(pg_advisory_xact_lock(hashtext('guest-email:' || :normalizedEmail)) AS text)", nativeQuery = true)
    String lockEmail(@Param("normalizedEmail") String normalizedEmail);
}
