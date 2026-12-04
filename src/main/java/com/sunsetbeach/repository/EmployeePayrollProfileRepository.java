package com.sunsetbeach.repository;

import com.sunsetbeach.entity.EmployeePayrollProfileEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeePayrollProfileRepository extends JpaRepository<EmployeePayrollProfileEntity, String> {

    Optional<EmployeePayrollProfileEntity> findByEmployeeUserId(String employeeUserId);

    /** Locked until the transaction ends: two saves of one profile go one after another. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from EmployeePayrollProfileEntity p where p.employeeUserId = :employeeUserId")
    Optional<EmployeePayrollProfileEntity> findByEmployeeUserIdForUpdate(@Param("employeeUserId") String employeeUserId);
}
