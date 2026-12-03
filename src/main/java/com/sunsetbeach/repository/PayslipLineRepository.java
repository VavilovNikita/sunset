package com.sunsetbeach.repository;

import com.sunsetbeach.entity.PayslipLineEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayslipLineRepository extends JpaRepository<PayslipLineEntity, String> {

    List<PayslipLineEntity> findByPayslipId(String payslipId);

    List<PayslipLineEntity> findByPayslipIdIn(Collection<String> payslipIds);

    void deleteByPayslipId(String payslipId);
}
