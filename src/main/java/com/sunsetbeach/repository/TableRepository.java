package com.sunsetbeach.repository;

import com.sunsetbeach.entity.TableEntity;
import com.sunsetbeach.model.Zone;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TableRepository extends JpaRepository<TableEntity, String> {

    List<TableEntity> findByZone(Zone zone);

    List<TableEntity> findByZoneNot(Zone zone);

    /** {@code SELECT ... FOR UPDATE} - two waiters opening one free table: the second waits and then sees the first one's order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TableEntity t where t.id = :id")
    Optional<TableEntity> findByIdForUpdate(@Param("id") String id);
}
