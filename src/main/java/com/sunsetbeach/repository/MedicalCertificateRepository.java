package com.sunsetbeach.repository;

import com.sunsetbeach.entity.MedicalCertificateEntity;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MedicalCertificateRepository
        extends JpaRepository<MedicalCertificateEntity, String>, JpaSpecificationExecutor<MedicalCertificateEntity> {

    /** Every certificate overlapping {@code [from, to]}, newest first - the roster month's one query. */
    @Query("""
            select c from MedicalCertificateEntity c
             where c.fromDate <= :to and c.toDate >= :from
             order by c.createdAt desc, c.id desc
            """)
    List<MedicalCertificateEntity> findOverlapping(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** The row locked until the transaction ends: two changes to one certificate's files go one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from MedicalCertificateEntity c where c.id = :id")
    Optional<MedicalCertificateEntity> findByIdForUpdate(@Param("id") String id);
}
