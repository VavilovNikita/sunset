package com.sunsetbeach.repository;

import com.sunsetbeach.entity.PayslipTemplateLineEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayslipTemplateLineRepository extends JpaRepository<PayslipTemplateLineEntity, String> {

    List<PayslipTemplateLineEntity> findAllByOrderBySideAscPositionAsc();
}
