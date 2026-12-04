package com.sunsetbeach.repository;

import com.sunsetbeach.entity.EmployeePayrollStandardLineEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeePayrollStandardLineRepository extends JpaRepository<EmployeePayrollStandardLineEntity, String> {

    List<EmployeePayrollStandardLineEntity> findByProfileId(String profileId);

    List<EmployeePayrollStandardLineEntity> findByProfileIdIn(Collection<String> profileIds);
}
