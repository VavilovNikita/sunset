package com.sunsetbeach.service;

import com.sunsetbeach.entity.PayslipSettingsEntity;
import com.sunsetbeach.entity.PayslipTemplateLineEntity;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.PayslipSettings;
import com.sunsetbeach.model.PayslipSettingsInput;
import com.sunsetbeach.model.PayslipSide;
import com.sunsetbeach.model.PayslipTemplateLine;
import com.sunsetbeach.repository.PayslipSettingsRepository;
import com.sunsetbeach.repository.PayslipTemplateLineRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code GET/PUT /settings/payslip}: the template a NEW payslip copies - the printed texts and the two ordered
 * label lists (V172 seeds the hotel's own). ADMIN only like every {@code /settings/**} route. A payslip made
 * earlier is never touched by a change here: its labels are copies, its company texts are copied again only when
 * it is issued.
 */
@Service
public class PayslipSettingsService {

    public static final int MAX_LINES_PER_SIDE = 20;
    public static final int MAX_LABEL_LENGTH = 60;

    private final PayslipSettingsRepository settingsRepository;
    private final PayslipTemplateLineRepository lineRepository;
    private final AuditLogService auditLogService;

    public PayslipSettingsService(
            PayslipSettingsRepository settingsRepository,
            PayslipTemplateLineRepository lineRepository,
            AuditLogService auditLogService) {
        this.settingsRepository = settingsRepository;
        this.lineRepository = lineRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public PayslipSettings get() {
        return toDto(entity(), lineRepository.findAllByOrderBySideAscPositionAsc());
    }

    /** The row always exists - V172 seeds it and nothing deletes it. */
    PayslipSettingsEntity entity() {
        return settingsRepository.findById(PayslipSettingsEntity.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("PayslipSettings row is missing - V172 seeds it"));
    }

    /** The template's lines of one side, in order. */
    List<PayslipTemplateLineEntity> templateLines(PayslipSide side) {
        return lineRepository.findAllByOrderBySideAscPositionAsc().stream()
                .filter(line -> line.getSide().equals(side.getValue()))
                .toList();
    }

    @Transactional
    public PayslipSettings update(PayslipSettingsInput input) {
        List<PayslipTemplateLine> income = cleanLines("incomeLines", input.getIncomeLines());
        List<PayslipTemplateLine> deduction = cleanLines("deductionLines", input.getDeductionLines());

        PayslipSettingsEntity entity = entity();
        List<PayslipTemplateLineEntity> existing = lineRepository.findAllByOrderBySideAscPositionAsc();

        List<String> changed = new ArrayList<>();
        if (!Objects.equals(entity.getTitle(), input.getTitle())) {
            changed.add("title");
        }
        if (!Objects.equals(entity.getCompanyNameTh(), input.getCompanyNameTh())) {
            changed.add("company name");
        }
        if (!Objects.equals(entity.getAddressTh(), input.getAddressTh())) {
            changed.add("Thai address");
        }
        if (!Objects.equals(entity.getAddressEn(), input.getAddressEn())) {
            changed.add("English address");
        }
        if (!sameLines(existing, PayslipSide.INCOME, income)) {
            changed.add("income lines");
        }
        if (!sameLines(existing, PayslipSide.DEDUCTION, deduction)) {
            changed.add("deduction lines");
        }
        // An unchanged PUT writes and records nothing - same as the other settings.
        if (changed.isEmpty()) {
            return toDto(entity, existing);
        }

        entity.setTitle(input.getTitle());
        entity.setCompanyNameTh(input.getCompanyNameTh());
        entity.setAddressTh(input.getAddressTh());
        entity.setAddressEn(input.getAddressEn());
        settingsRepository.saveAndFlush(entity);

        if (changed.contains("income lines") || changed.contains("deduction lines")) {
            // Delete first and flush: Hibernate would otherwise run the inserts before the deletes and meet the
            // (side, position) unique key.
            lineRepository.deleteAllInBatch();
            lineRepository.flush();
            lineRepository.saveAll(entities(PayslipSide.INCOME, income));
            lineRepository.saveAll(entities(PayslipSide.DEDUCTION, deduction));
            lineRepository.flush();
        }

        // Names what changed, never the texts or labels themselves.
        auditLogService.record(
                AuditAction.PAYSLIP_SETTINGS_UPDATED,
                AuditEntityType.SETTINGS,
                null,
                "Payslip template changed: " + String.join(", ", changed));
        return toDto(entity, lineRepository.findAllByOrderBySideAscPositionAsc());
    }

    private static List<PayslipTemplateLine> cleanLines(String field, List<PayslipTemplateLine> lines) {
        if (lines == null || lines.isEmpty()) {
            throw ValidationException.field(field, "At least one line is needed");
        }
        if (lines.size() > MAX_LINES_PER_SIDE) {
            throw ValidationException.field(field, "At most " + MAX_LINES_PER_SIDE + " lines");
        }
        List<PayslipTemplateLine> cleaned = new ArrayList<>();
        for (PayslipTemplateLine line : lines) {
            String label = line.getLabel() == null ? "" : line.getLabel().strip();
            if (label.isEmpty()) {
                throw ValidationException.field(field, "A line needs a name");
            }
            if (label.length() > MAX_LABEL_LENGTH) {
                throw ValidationException.field(field, "A line name is at most " + MAX_LABEL_LENGTH + " characters");
            }
            cleaned.add(new PayslipTemplateLine(label, Boolean.TRUE.equals(line.getAllowsNote())));
        }
        return cleaned;
    }

    private static boolean sameLines(List<PayslipTemplateLineEntity> existing, PayslipSide side, List<PayslipTemplateLine> wanted) {
        List<PayslipTemplateLineEntity> current = existing.stream().filter(l -> l.getSide().equals(side.getValue())).toList();
        if (current.size() != wanted.size()) {
            return false;
        }
        for (int i = 0; i < current.size(); i++) {
            if (!current.get(i).getLabel().equals(wanted.get(i).getLabel())
                    || current.get(i).isAllowsNote() != wanted.get(i).getAllowsNote()) {
                return false;
            }
        }
        return true;
    }

    private static List<PayslipTemplateLineEntity> entities(PayslipSide side, List<PayslipTemplateLine> lines) {
        List<PayslipTemplateLineEntity> result = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            PayslipTemplateLineEntity entity = new PayslipTemplateLineEntity();
            entity.setSide(side.getValue());
            entity.setPosition(i);
            entity.setLabel(lines.get(i).getLabel());
            entity.setAllowsNote(lines.get(i).getAllowsNote());
            result.add(entity);
        }
        return result;
    }

    private static PayslipSettings toDto(PayslipSettingsEntity entity, List<PayslipTemplateLineEntity> lines) {
        PayslipSettings dto = new PayslipSettings();
        dto.setTitle(entity.getTitle());
        dto.setCompanyNameTh(entity.getCompanyNameTh());
        dto.setAddressTh(entity.getAddressTh());
        dto.setAddressEn(entity.getAddressEn());
        dto.setIncomeLines(lines.stream().filter(l -> l.getSide().equals(PayslipSide.INCOME.getValue())).map(PayslipSettingsService::line).toList());
        dto.setDeductionLines(lines.stream().filter(l -> l.getSide().equals(PayslipSide.DEDUCTION.getValue())).map(PayslipSettingsService::line).toList());
        dto.setUpdatedAt(TimestampFormat.toUtc(entity.getUpdatedAt()));
        return dto;
    }

    private static PayslipTemplateLine line(PayslipTemplateLineEntity entity) {
        return new PayslipTemplateLine(entity.getLabel(), entity.isAllowsNote());
    }
}
