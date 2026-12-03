package com.sunsetbeach.repository;

import com.sunsetbeach.entity.PayslipEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayslipRepository extends JpaRepository<PayslipEntity, String> {

    List<PayslipEntity> findByPeriod(String period);

    List<PayslipEntity> findByEmployeeUserId(String employeeUserId);

    List<PayslipEntity> findByEmployeeUserIdAndPeriod(String employeeUserId, String period);

    /** The employee's live (not void) payslip of a month - at most one, the partial unique index sees to that. */
    Optional<PayslipEntity> findFirstByEmployeeUserIdAndPeriodAndStatusNot(String employeeUserId, String period, String status);

    /** The employee's most recent payslip that is not void: latest month, then latest made. */
    Optional<PayslipEntity> findFirstByEmployeeUserIdAndStatusNotOrderByPeriodDescCreatedAtDescIdDesc(String employeeUserId, String status);

    List<PayslipEntity> findByPeriodAndStatusNot(String period, String status);

    /** The row locked until the transaction ends: an edit, an issue and a void of one slip go one after another. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PayslipEntity p where p.id = :id")
    Optional<PayslipEntity> findByIdForUpdate(@Param("id") String id);
}
