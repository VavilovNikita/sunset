package com.sunsetbeach.service;

import com.sunsetbeach.entity.EmployeePayrollProfileEntity;
import com.sunsetbeach.entity.EmployeePayrollStandardLineEntity;
import com.sunsetbeach.entity.PayslipEntity;
import com.sunsetbeach.entity.PayslipLineEntity;
import com.sunsetbeach.entity.PayslipTemplateLineEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.SqlStates;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.PayslipFixedLineInput;
import com.sunsetbeach.model.PayslipProfile;
import com.sunsetbeach.model.PayslipProfileInput;
import com.sunsetbeach.model.PayslipProfileLine;
import com.sunsetbeach.model.PayslipProfileLineInput;
import com.sunsetbeach.model.PayslipProfileOverview;
import com.sunsetbeach.model.PayslipSaveAsProfileInput;
import com.sunsetbeach.model.PayslipSide;
import com.sunsetbeach.model.PayslipTemplateLine;
import com.sunsetbeach.repository.EmployeePayrollProfileRepository;
import com.sunsetbeach.repository.EmployeePayrollStandardLineRepository;
import com.sunsetbeach.repository.PayslipLineRepository;
import com.sunsetbeach.repository.PayslipRepository;
import com.sunsetbeach.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The payroll profile (Staff -> Payslips -> Employees): the details that do not change from one payslip to the next
 * and the standard amounts of template lines. Who may call it is the route's business (ADMIN or the HR job
 * function, like every payslip route). A profile is updated in place - it is a fact about the person, not an agreed
 * term; the history is the audit log and the issued slips - and it never touches a slip already made.
 *
 * <p>A standard amount belongs to a template line by side + label, not by id: the template's lines are replaced when
 * it is edited. One whose label the template no longer has is kept and ignored, and shown as such.
 *
 * <p>Audit entries name the employee and which fields changed - never an amount or a text.
 */
@Service
public class PayslipProfileService {

    private final EmployeePayrollProfileRepository profileRepository;
    private final EmployeePayrollStandardLineRepository standardLineRepository;
    private final PayslipRepository payslipRepository;
    private final PayslipLineRepository payslipLineRepository;
    private final PayslipSettingsService settingsService;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    public PayslipProfileService(
            EmployeePayrollProfileRepository profileRepository,
            EmployeePayrollStandardLineRepository standardLineRepository,
            PayslipRepository payslipRepository,
            PayslipLineRepository payslipLineRepository,
            PayslipSettingsService settingsService,
            UserRepository userRepository,
            AuditLogService auditLogService) {
        this.profileRepository = profileRepository;
        this.standardLineRepository = standardLineRepository;
        this.payslipRepository = payslipRepository;
        this.payslipLineRepository = payslipLineRepository;
        this.settingsService = settingsService;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    // ---- reads ------------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PayslipProfileOverview overview() {
        List<PayslipTemplateLineEntity> templateLines = settingsService.templateLines(PayslipSide.INCOME);
        List<PayslipTemplateLineEntity> deductionLines = settingsService.templateLines(PayslipSide.DEDUCTION);
        Map<String, Integer> order = templateOrder();

        Map<String, EmployeePayrollProfileEntity> profiles = profileRepository.findAll().stream()
                .collect(Collectors.toMap(EmployeePayrollProfileEntity::getEmployeeUserId, p -> p));
        Map<String, List<EmployeePayrollStandardLineEntity>> lines = standardLineRepository
                .findByProfileIdIn(profiles.values().stream().map(EmployeePayrollProfileEntity::getId).toList()).stream()
                .collect(Collectors.groupingBy(EmployeePayrollStandardLineEntity::getProfileId));

        List<PayslipProfile> employees = userRepository.findAll().stream()
                .filter(u -> u.isActive() || profiles.containsKey(u.getId()))
                .sorted(Comparator.comparing((UserEntity u) -> recordName(u).toLowerCase()).thenComparing(UserEntity::getId))
                .map(u -> {
                    EmployeePayrollProfileEntity profile = profiles.get(u.getId());
                    return toDto(u, profile, profile == null ? List.of() : lines.getOrDefault(profile.getId(), List.of()), order);
                })
                .toList();

        PayslipProfileOverview overview = new PayslipProfileOverview();
        overview.setIncomeLines(templateLines.stream().map(PayslipProfileService::templateDto).toList());
        overview.setDeductionLines(deductionLines.stream().map(PayslipProfileService::templateDto).toList());
        overview.setEmployees(employees);
        return overview;
    }

    /** What a new payslip is prefilled from; empty when the employee has no profile row. */
    Optional<Loaded> load(String employeeUserId) {
        return profileRepository.findByEmployeeUserId(employeeUserId).map(p -> new Loaded(p, amounts(p.getId())));
    }

    /** A profile and its standard amounts by {@code SIDE|label}. */
    record Loaded(EmployeePayrollProfileEntity profile, Map<String, BigDecimal> standardAmounts) {
        /** Has something to prefill from: a text field or a standard amount. */
        boolean hasContent() {
            return profile.hasText() || !standardAmounts.isEmpty();
        }
    }

    /** Employee id -> the name to sort by (the printed name if set, else null), for every profile with content. */
    Map<String, String> employeesWithContent() {
        List<EmployeePayrollProfileEntity> profiles = profileRepository.findAll();
        Set<String> withLines = standardLineRepository
                .findByProfileIdIn(profiles.stream().map(EmployeePayrollProfileEntity::getId).toList()).stream()
                .map(EmployeePayrollStandardLineEntity::getProfileId)
                .collect(Collectors.toSet());
        Map<String, String> result = new LinkedHashMap<>();
        for (EmployeePayrollProfileEntity p : profiles) {
            if (p.hasText() || withLines.contains(p.getId())) {
                result.put(p.getEmployeeUserId(), p.getDisplayName());
            }
        }
        return result;
    }

    private Map<String, BigDecimal> amounts(String profileId) {
        Map<String, BigDecimal> result = new HashMap<>();
        for (EmployeePayrollStandardLineEntity line : standardLineRepository.findByProfileId(profileId)) {
            result.put(key(line.getSide(), line.getLabel()), line.getAmount());
        }
        return result;
    }

    static String key(String side, String label) {
        return side + "|" + label;
    }

    // ---- writes -----------------------------------------------------------------------------------------

    @Transactional
    public PayslipProfile update(String employeeUserId, PayslipProfileInput input, String callerId) {
        UserEntity employee = userRepository.findById(employeeUserId).orElseThrow(() -> new NotFoundException("Employee not found"));
        Texts texts = new Texts(
                PayslipService.optionalText("displayName", input.getDisplayName()),
                PayslipService.optionalText("department", input.getDepartment()),
                PayslipService.optionalText("position", input.getPosition()),
                PayslipService.parseJoinDate(input.getJoinDate()),
                PayslipService.optionalText("codeName", input.getCodeName()));
        return apply(employee, texts, parseStandardLines(input.getStandardLines()), callerId);
    }

    @Transactional
    public PayslipProfile saveAsProfile(String payslipId, PayslipSaveAsProfileInput input, String callerId) {
        PayslipEntity slip = payslipRepository.findById(payslipId).orElseThrow(() -> new NotFoundException("Payslip not found"));
        if (PayslipEntity.VOID.equals(slip.getStatus())) {
            throw new ConflictException("A void payslip cannot be saved as the employee's defaults. Use the corrected one instead.");
        }
        UserEntity employee = userRepository.findById(slip.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));

        Map<String, PayslipLineEntity> slipLines = new LinkedHashMap<>();
        for (PayslipLineEntity line : payslipLineRepository.findByPayslipId(payslipId).stream()
                .sorted(Comparator.comparing((PayslipLineEntity l) -> PayslipSide.INCOME.getValue().equals(l.getSide()) ? 0 : 1)
                        .thenComparingInt(PayslipLineEntity::getPosition)).toList()) {
            slipLines.putIfAbsent(key(line.getSide(), line.getLabel()), line);
        }
        Set<String> marked = new HashSet<>();
        for (PayslipFixedLineInput fixed : input.getFixedLines() == null ? List.<PayslipFixedLineInput>of() : input.getFixedLines()) {
            String k = key(fixed.getSide().getValue(), fixed.getLabel() == null ? "" : fixed.getLabel());
            if (!slipLines.containsKey(k)) {
                throw ValidationException.field("fixedLines", "\"" + fixed.getLabel() + "\" is not a line of this payslip");
            }
            if (!marked.add(k)) {
                throw ValidationException.field("fixedLines", "\"" + fixed.getLabel() + "\" is given twice");
            }
        }

        // The lines of this slip are decided by the marks; standard amounts for other labels are left alone.
        Map<String, BigDecimal> desired = new LinkedHashMap<>(
                profileRepository.findByEmployeeUserId(employee.getId()).map(p -> amounts(p.getId())).orElseGet(HashMap::new));
        for (Map.Entry<String, PayslipLineEntity> slipLine : slipLines.entrySet()) {
            if (marked.contains(slipLine.getKey())) {
                desired.put(slipLine.getKey(), slipLine.getValue().getAmount());
            } else {
                desired.remove(slipLine.getKey());
            }
        }
        Texts texts = new Texts(slip.getEmployeeName(), slip.getDepartment(), slip.getPosition(), slip.getJoinDate(), slip.getCodeName());
        return apply(employee, texts, desired, callerId);
    }

    /** The profile's printed texts, as the form or a slip gives them. */
    private record Texts(String displayName, String department, String position, LocalDate joinDate, String codeName) {}

    /** Makes the stored profile exactly this, and audits what changed. An unchanged save writes nothing. */
    private PayslipProfile apply(UserEntity employee, Texts texts, Map<String, BigDecimal> desired, String callerId) {
        EmployeePayrollProfileEntity profile = profileRepository.findByEmployeeUserIdForUpdate(employee.getId()).orElse(null);
        boolean empty = desired.isEmpty() && texts.displayName() == null && texts.department() == null
                && texts.position() == null && texts.joinDate() == null && texts.codeName() == null;
        if (profile == null && empty) {
            return toDto(employee, null, List.of(), templateOrder());
        }
        boolean created = profile == null;
        List<String> changed = new ArrayList<>();
        if (created) {
            profile = new EmployeePayrollProfileEntity();
            profile.setEmployeeUserId(employee.getId());
        }
        if (!Objects.equals(profile.getDisplayName(), texts.displayName())) {
            changed.add("name");
        }
        if (!Objects.equals(profile.getDepartment(), texts.department())) {
            changed.add("department");
        }
        if (!Objects.equals(profile.getPosition(), texts.position())) {
            changed.add("position");
        }
        if (!Objects.equals(profile.getJoinDate(), texts.joinDate())) {
            changed.add("join date");
        }
        if (!Objects.equals(profile.getCodeName(), texts.codeName())) {
            changed.add("code name");
        }

        List<EmployeePayrollStandardLineEntity> existing = created ? List.of() : standardLineRepository.findByProfileId(profile.getId());
        Map<String, EmployeePayrollStandardLineEntity> existingByKey = new HashMap<>();
        for (EmployeePayrollStandardLineEntity line : existing) {
            existingByKey.put(key(line.getSide(), line.getLabel()), line);
        }
        boolean linesChanged = existingByKey.size() != desired.size();
        for (Map.Entry<String, BigDecimal> want : desired.entrySet()) {
            EmployeePayrollStandardLineEntity have = existingByKey.get(want.getKey());
            if (have == null || have.getAmount().compareTo(want.getValue()) != 0) {
                linesChanged = true;
            }
        }
        if (linesChanged) {
            changed.add("fixed amounts");
        }
        if (changed.isEmpty()) {
            return toDto(employee, profile, existing, templateOrder());
        }

        profile.setDisplayName(texts.displayName());
        profile.setDepartment(texts.department());
        profile.setPosition(texts.position());
        profile.setJoinDate(texts.joinDate());
        profile.setCodeName(texts.codeName());
        profile.setUpdatedByUserId(callerId);
        try {
            profile = profileRepository.saveAndFlush(profile);
        } catch (DataIntegrityViolationException e) {
            if (SqlStates.is(e, SqlStates.UNIQUE_VIOLATION)) {
                throw new ConflictException("This employee's profile was just created by someone else. Reload it and save again.");
            }
            throw e;
        }

        List<EmployeePayrollStandardLineEntity> now = new ArrayList<>();
        for (EmployeePayrollStandardLineEntity line : existing) {
            if (!desired.containsKey(key(line.getSide(), line.getLabel()))) {
                standardLineRepository.delete(line);
            }
        }
        for (Map.Entry<String, BigDecimal> want : desired.entrySet()) {
            EmployeePayrollStandardLineEntity line = existingByKey.get(want.getKey());
            if (line == null) {
                int cut = want.getKey().indexOf('|');
                line = new EmployeePayrollStandardLineEntity();
                line.setProfileId(profile.getId());
                line.setSide(want.getKey().substring(0, cut));
                line.setLabel(want.getKey().substring(cut + 1));
            }
            line.setAmount(want.getValue());
            now.add(standardLineRepository.save(line));
        }
        standardLineRepository.flush();

        auditLogService.record(AuditAction.PAYSLIP_PROFILE_UPDATED, AuditEntityType.PAYSLIP, employee.getId(),
                "Payroll profile of " + recordName(employee) + (created ? " created: " : " changed: ") + String.join(", ", changed));
        return toDto(employee, profile, now, templateOrder());
    }

    /** Side + label -> amount; a blank amount is not a standard amount. */
    private static Map<String, BigDecimal> parseStandardLines(List<PayslipProfileLineInput> given) {
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        Set<String> seenKeys = new HashSet<>();
        for (PayslipProfileLineInput line : given == null ? List.<PayslipProfileLineInput>of() : given) {
            String label = line.getLabel() == null ? "" : com.sunsetbeach.util.NameText.strip(line.getLabel());
            if (label.isEmpty()) {
                throw ValidationException.field("standardLines", "A line needs its label");
            }
            String text = line.getAmount() == null ? "" : line.getAmount().strip();
            String k = key(line.getSide().getValue(), label);
            if (!seenKeys.add(k)) {
                throw ValidationException.field("standardLines", "\"" + label + "\" is given twice");
            }
            if (text.isEmpty() || text.equals("-")) {
                continue;
            }
            result.put(k, parseAmount(label, text));
        }
        return result;
    }

    private static BigDecimal parseAmount(String label, String text) {
        String refusal = "The amount for \"" + label + "\" must be a number from 0 to 9,999,999.99 with at most two decimals";
        // Plain digits only: no sign, no exponent ("1e3"), at most seven integer digits and two decimals, which is the
        // 0..9,999,999.99 range in one rule.
        if (!text.matches("\\d{1,7}(\\.\\d{1,2})?")) {
            throw ValidationException.field("standardLines", refusal);
        }
        BigDecimal amount = new BigDecimal(text);
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    // ---- mapping ----------------------------------------------------------------------------------------

    /** Template position of every side + label: income before deduction, in template order. */
    private Map<String, Integer> templateOrder() {
        Map<String, Integer> order = new HashMap<>();
        int i = 0;
        for (PayslipSide side : PayslipSide.values()) {
            for (PayslipTemplateLineEntity t : settingsService.templateLines(side)) {
                order.putIfAbsent(key(side.getValue(), t.getLabel()), (side == PayslipSide.INCOME ? 0 : 1000) + i++);
            }
        }
        return order;
    }

    private static String recordName(UserEntity user) {
        String full = user.getFullName();
        return full != null && !full.isBlank() ? full.strip() : user.getName();
    }

    private static PayslipTemplateLine templateDto(PayslipTemplateLineEntity line) {
        PayslipTemplateLine dto = new PayslipTemplateLine();
        dto.setLabel(line.getLabel());
        dto.setAllowsNote(line.isAllowsNote());
        return dto;
    }

    private static PayslipProfile toDto(UserEntity user, EmployeePayrollProfileEntity profile,
            List<EmployeePayrollStandardLineEntity> lines, Map<String, Integer> order) {
        PayslipProfile dto = new PayslipProfile();
        dto.setEmployeeUserId(user.getId());
        dto.setEmployeeName(recordName(user));
        dto.setActive(user.isActive());
        dto.setHasProfile(profile != null);
        if (profile != null) {
            dto.setDisplayName(profile.getDisplayName());
            dto.setDepartment(profile.getDepartment());
            dto.setPosition(profile.getPosition());
            if (profile.getJoinDate() != null) {
                dto.setJoinDate(profile.getJoinDate().toString());
            }
            dto.setCodeName(profile.getCodeName());
        }
        dto.setStandardLines(lines.stream()
                .sorted(Comparator.comparing((EmployeePayrollStandardLineEntity l) -> order.getOrDefault(key(l.getSide(), l.getLabel()), Integer.MAX_VALUE))
                        .thenComparing(l -> PayslipSide.INCOME.getValue().equals(l.getSide()) ? 0 : 1)
                        .thenComparing(EmployeePayrollStandardLineEntity::getLabel))
                .map(l -> {
                    PayslipProfileLine out = new PayslipProfileLine();
                    out.setSide(PayslipSide.fromValue(l.getSide()));
                    out.setLabel(l.getLabel());
                    out.setAmount(PriceFormat.asDecimalString(l.getAmount()));
                    out.setInTemplate(order.containsKey(key(l.getSide(), l.getLabel())));
                    return out;
                })
                .toList());
        return dto;
    }
}
