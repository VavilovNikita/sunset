package com.sunsetbeach.repository;

import com.sunsetbeach.entity.ShiftCodeEntity;
import com.sunsetbeach.model.StaffArea;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShiftCodeRepository extends JpaRepository<ShiftCodeEntity, String> {

    List<ShiftCodeEntity> findByActiveTrue();

    List<ShiftCodeEntity> findByStaffAreaAndActiveTrue(StaffArea staffArea);

    /** The shared (not area-scoped) half of the resolved view {@link com.sunsetbeach.service.ShiftCodeService#list} builds for one area. */
    List<ShiftCodeEntity> findByStaffAreaIsNullAndActiveTrue();

    /**
     * The row a new version of the same code retires - see V57's own comment. {@code staffArea}
     * may be null (a shared code); Spring Data JPA compiles a null-valued equality parameter to
     * {@code IS NULL} rather than {@code = NULL} (which would never match), so this correctly
     * retires only the previous version of the *same* scope - a shared and an area-scoped row
     * sharing a {@code code} string never retire each other.
     */
    Optional<ShiftCodeEntity> findByStaffAreaAndCodeAndActiveTrue(StaffArea staffArea, String code);

    /**
     * The version of {@code code} whose hours apply on {@code date}: the one starting latest on or before it. {@code code}
     * itself when every version starts later. Every write that puts a code on a day asks this - a version saved today
     * for next month must not change a shift planned this month.
     */
    default ShiftCodeEntity versionOn(ShiftCodeEntity code, LocalDate date) {
        return findByStaffAreaAndCode(code.getStaffArea(), code.getCode()).stream()
                .filter(v -> !v.getEffectiveFrom().isAfter(date))
                .max(Comparator.comparing(ShiftCodeEntity::getEffectiveFrom))
                .orElse(code);
    }

    /** Every version, active or retired, of one {@code (staffArea, code)} - same null-means-shared handling as above. */
    List<ShiftCodeEntity> findByStaffAreaAndCode(StaffArea staffArea, String code);
}
