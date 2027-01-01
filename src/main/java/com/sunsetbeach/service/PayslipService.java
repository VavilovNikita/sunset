package com.sunsetbeach.service;

import com.sunsetbeach.entity.EmployeePayrollProfileEntity;
import com.sunsetbeach.entity.PayslipEntity;
import com.sunsetbeach.entity.PayslipLineEntity;
import com.sunsetbeach.entity.PayslipSettingsEntity;
import com.sunsetbeach.entity.PayslipTemplateLineEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.SqlStates;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.Payslip;
import com.sunsetbeach.model.PayslipLine;
import com.sunsetbeach.model.PayslipLineInput;
import com.sunsetbeach.model.PayslipIssueAllResult;
import com.sunsetbeach.model.PayslipIssueFailure;
import com.sunsetbeach.model.PayslipPrefillSource;
import com.sunsetbeach.model.PayslipPrepareResult;
import com.sunsetbeach.model.PayslipSide;
import com.sunsetbeach.model.PayslipStatus;
import com.sunsetbeach.model.PayslipSummary;
import com.sunsetbeach.model.PayslipUpdateInput;
import com.sunsetbeach.model.StaffArea;
import com.sunsetbeach.repository.PayslipLineRepository;
import com.sunsetbeach.repository.PayslipRepository;
import com.sunsetbeach.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Payslips (Staff -> Payslips). Pay is a monthly salary the accountant keeps off-system, so a payslip is typed in
 * by hand: this service stores it, computes the three totals and keeps the record. It never reads the roster,
 * attendance, certificates or pay rates.
 *
 * <p>Who may call it is the route's business (ADMIN or the HR job function - {@code SecurityConfig}); a manager
 * without HR never gets here.
 *
 * <p>A draft is edited whole; an issued slip is frozen; a mistake on an issued slip is voided and a new draft
 * started - nothing is ever deleted once issued. One live (not void) slip per employee and month is a partial
 * unique index, so a race between two creates is decided by the database. Audit entries name the employee and
 * the month and never an amount.
 */
@Service
public class PayslipService {

    private static final Logger log = LoggerFactory.getLogger(PayslipService.class);

    public static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999.99");
    public static final int MAX_NOTE_LENGTH = 60;
    public static final int MAX_FIELD_LENGTH = 80;
    public static final int MAX_REASON_LENGTH = 300;

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final PayslipRepository payslipRepository;
    private final PayslipLineRepository lineRepository;
    private final PayslipSettingsService settingsService;
    private final PayslipProfileService profileService;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final Clock clock;
    private final TransactionTemplate tx;

    public PayslipService(
            PayslipRepository payslipRepository,
            PayslipLineRepository lineRepository,
            PayslipSettingsService settingsService,
            PayslipProfileService profileService,
            UserRepository userRepository,
            AuditLogService auditLogService,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.tx = new TransactionTemplate(transactionManager);
        this.payslipRepository = payslipRepository;
        this.lineRepository = lineRepository;
        this.settingsService = settingsService;
        this.profileService = profileService;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    // ---- reads ------------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<PayslipSummary> list(String period, String employeeUserId) {
        boolean hasPeriod = period != null && !period.isBlank();
        boolean hasEmployee = employeeUserId != null && !employeeUserId.isBlank();
        if (!hasPeriod && !hasEmployee) {
            throw ValidationException.field("period", "Give a month or an employee");
        }
        List<PayslipEntity> slips;
        if (hasPeriod) {
            String month = parsePeriod("period", period).toString();
            slips = hasEmployee
                    ? payslipRepository.findByEmployeeUserIdAndPeriod(employeeUserId, month)
                    : payslipRepository.findByPeriod(month);
        } else {
            slips = payslipRepository.findByEmployeeUserId(employeeUserId);
        }
        Comparator<PayslipEntity> order = hasPeriod
                ? Comparator.comparing((PayslipEntity p) -> p.getEmployeeName().toLowerCase()).thenComparing(PayslipEntity::getCreatedAt)
                : Comparator.comparing(PayslipEntity::getPeriod).reversed().thenComparing(PayslipEntity::getCreatedAt, Comparator.reverseOrder());
        slips = slips.stream().sorted(order).toList();

        Map<String, List<PayslipLineEntity>> linesBySlip = lineRepository
                .findByPayslipIdIn(slips.stream().map(PayslipEntity::getId).toList()).stream()
                .collect(Collectors.groupingBy(PayslipLineEntity::getPayslipId));
        return slips.stream().map(p -> summary(p, linesBySlip.getOrDefault(p.getId(), List.of()))).toList();
    }

    @Transactional(readOnly = true)
    public Payslip get(String id) {
        PayslipEntity slip = payslipRepository.findById(id).orElseThrow(() -> new NotFoundException("Payslip not found"));
        return toDto(slip, lineRepository.findByPayslipId(id));
    }

    // ---- create / prepare -------------------------------------------------------------------------------

    @Transactional
    public Payslip create(String employeeUserId, String period, String callerId) {
        YearMonth month = parsePeriod("period", period);
        requireNotTooFarAhead(month);
        UserEntity employee = userRepository.findById(employeeUserId).orElseThrow(() -> new NotFoundException("Employee not found"));
        if (!employee.isActive()) {
            throw ValidationException.field("employeeUserId", "A deactivated employee gets no new payslip");
        }
        payslipRepository.findFirstByEmployeeUserIdAndPeriodAndStatusNot(employeeUserId, month.toString(), PayslipEntity.VOID)
                .ifPresent(existing -> {
                    throw alreadyThere(existing);
                });
        Prefilled made = newDraftFromTemplate(employee, month, callerId);
        auditCreated(made.slip());
        Payslip dto = toDto(made.slip(), lineRepository.findByPayslipId(made.slip().getId()));
        dto.setPrefilledFrom(made.from());
        return dto;
    }

    @Transactional
    public PayslipPrepareResult prepare(String period, String callerId) {
        YearMonth month = parsePeriod("period", period);
        requireNotTooFarAhead(month);
        // Who gets a draft: everyone with a live slip last month, and everyone whose profile has something in it.
        Map<String, String> sortName = new LinkedHashMap<>();
        for (PayslipEntity before : payslipRepository.findByPeriodAndStatusNot(month.minusMonths(1).toString(), PayslipEntity.VOID)) {
            sortName.putIfAbsent(before.getEmployeeUserId(), before.getEmployeeName());
        }
        profileService.employeesWithContent().forEach((employeeId, name) -> sortName.putIfAbsent(employeeId, name));
        Map<String, UserEntity> users = userRepository.findAllById(sortName.keySet()).stream()
                .collect(Collectors.toMap(UserEntity::getId, u -> u));
        List<PayslipEntity> created = new ArrayList<>();
        List<String> ordered = sortName.keySet().stream()
                .sorted(Comparator.comparing((String id) -> {
                    String name = sortName.get(id);
                    UserEntity user = users.get(id);
                    return (name != null ? name : user == null ? "" : displayName(user)).toLowerCase();
                }).thenComparing(Comparator.naturalOrder()))
                .toList();
        for (String employeeId : ordered) {
            UserEntity employee = users.get(employeeId);
            if (employee == null || !employee.isActive()) {
                continue;
            }
            if (payslipRepository.findFirstByEmployeeUserIdAndPeriodAndStatusNot(employeeId, month.toString(), PayslipEntity.VOID).isPresent()) {
                continue;
            }
            PayslipEntity draft = newDraftFromTemplate(employee, month, callerId).slip();
            auditCreated(draft);
            created.add(draft);
        }
        Map<String, List<PayslipLineEntity>> lines = lineRepository
                .findByPayslipIdIn(created.stream().map(PayslipEntity::getId).toList()).stream()
                .collect(Collectors.groupingBy(PayslipLineEntity::getPayslipId));
        PayslipPrepareResult result = new PayslipPrepareResult();
        result.setCreated(created.stream().map(p -> summary(p, lines.getOrDefault(p.getId(), List.of()))).toList());
        return result;
    }

    /** A new draft and where its content came from. */
    private record Prefilled(PayslipEntity slip, PayslipPrefillSource from) {}

    /**
     * A draft with the current template's labels, saved. Snapshot fields: the employee's profile where it has a value,
     * else their latest non-void slip's, else the user record. Amounts: the profile's standard amounts if it has any
     * (every other line starts at zero), else the latest non-void slip's. Existing slips are never read for writing.
     */
    private Prefilled newDraftFromTemplate(UserEntity employee, YearMonth month, String callerId) {
        PayslipProfileService.Loaded loaded = profileService.load(employee.getId()).filter(PayslipProfileService.Loaded::hasContent).orElse(null);
        EmployeePayrollProfileEntity profile = loaded == null ? null : loaded.profile();
        Map<String, BigDecimal> standard = loaded == null ? Map.of() : loaded.standardAmounts();
        PayslipEntity source = payslipRepository
                .findFirstByEmployeeUserIdAndStatusNotOrderByPeriodDescCreatedAtDescIdDesc(employee.getId(), PayslipEntity.VOID)
                .orElse(null);
        PayslipEntity draft = blankDraft(employee.getId(), month, callerId);
        draft.setEmployeeName(firstNonNull(profile == null ? null : profile.getDisplayName(),
                source != null ? source.getEmployeeName() : displayName(employee)));
        draft.setDepartment(firstNonNull(profile == null ? null : profile.getDepartment(),
                source != null ? source.getDepartment() : departmentLabel(employee.getStaffArea())));
        draft.setPosition(firstNonNull(profile == null ? null : profile.getPosition(), source != null ? source.getPosition() : null));
        draft.setJoinDate(firstNonNull(profile == null ? null : profile.getJoinDate(), source != null ? source.getJoinDate() : null));
        draft.setCodeName(firstNonNull(profile == null ? null : profile.getCodeName(), source != null ? source.getCodeName() : null));

        Map<String, List<PayslipLineEntity>> sourceLines = new HashMap<>();
        if (source != null && standard.isEmpty()) {
            for (PayslipLineEntity line : lineRepository.findByPayslipId(source.getId()).stream()
                    .sorted(Comparator.comparingInt(PayslipLineEntity::getPosition)).toList()) {
                sourceLines.computeIfAbsent(line.getSide() + "|" + line.getLabel(), k -> new ArrayList<>()).add(line);
            }
        }
        PayslipEntity saved = saveNew(draft, employee.getId(), month);
        for (PayslipSide side : PayslipSide.values()) {
            List<PayslipTemplateLineEntity> template = settingsService.templateLines(side);
            Set<String> standardTaken = new HashSet<>();
            for (int i = 0; i < template.size(); i++) {
                PayslipTemplateLineEntity t = template.get(i);
                PayslipLineEntity line = new PayslipLineEntity();
                line.setPayslipId(saved.getId());
                line.setSide(side.getValue());
                line.setPosition(i);
                line.setLabel(t.getLabel());
                line.setAllowsNote(t.isAllowsNote());
                String key = side.getValue() + "|" + t.getLabel();
                if (!standard.isEmpty()) {
                    // A label twice in the template takes the standard amount once; the profile has one per label.
                    if (standard.containsKey(key) && standardTaken.add(key)) {
                        line.setAmount(standard.get(key));
                    }
                } else {
                    List<PayslipLineEntity> matches = sourceLines.get(key);
                    if (matches != null && !matches.isEmpty()) {
                        PayslipLineEntity match = matches.remove(0);
                        line.setAmount(match.getAmount());
                        line.setNote(t.isAllowsNote() ? match.getNote() : null);
                    }
                }
                lineRepository.save(line);
            }
        }
        PayslipPrefillSource from = loaded != null ? PayslipPrefillSource.EMPLOYEE_DEFAULTS
                : source != null ? PayslipPrefillSource.PREVIOUS_SLIP : PayslipPrefillSource.EMPLOYEE_RECORD;
        return new Prefilled(saved, from);
    }

    private static <T> T firstNonNull(T first, T second) {
        return first != null ? first : second;
    }

    private PayslipEntity blankDraft(String employeeUserId, YearMonth month, String callerId) {
        PayslipSettingsEntity settings = settingsService.entity();
        PayslipEntity draft = new PayslipEntity();
        draft.setEmployeeUserId(employeeUserId);
        draft.setPeriod(month.toString());
        copyCompanyTexts(settings, draft);
        draft.setStatus(PayslipEntity.DRAFT);
        draft.setCreatedByUserId(callerId);
        draft.setUpdatedByUserId(callerId);
        return draft;
    }

    private static void copyCompanyTexts(PayslipSettingsEntity settings, PayslipEntity slip) {
        slip.setTitle(settings.getTitle());
        slip.setCompanyNameTh(settings.getCompanyNameTh());
        slip.setAddressTh(settings.getAddressTh());
        slip.setAddressEn(settings.getAddressEn());
    }

    /** Inserts at once, so the one-live-slip-per-month index answers here and not at some later flush. */
    private PayslipEntity saveNew(PayslipEntity draft, String employeeUserId, YearMonth month) {
        try {
            return payslipRepository.saveAndFlush(draft);
        } catch (DataIntegrityViolationException e) {
            // The failed statement aborted the transaction, so the other slip is not looked up again.
            if (SqlStates.is(e, SqlStates.UNIQUE_VIOLATION)) {
                throw new ConflictException("This employee already has a payslip for " + DateText.month(month) + ". Open it instead.");
            }
            throw e;
        }
    }

    private static ConflictException alreadyThere(PayslipEntity existing) {
        return new ConflictException(existing.getEmployeeName() + " already has a payslip for "
                + DateText.isoMonth(existing.getPeriod()) + " (" + statusWord(existing.getStatus()) + "). Open it instead.");
    }

    private static String statusWord(String status) {
        return switch (status) {
            case PayslipEntity.DRAFT -> "draft";
            case PayslipEntity.ISSUED -> "issued";
            default -> "void";
        };
    }

    private void auditCreated(PayslipEntity slip) {
        auditLogService.record(AuditAction.PAYSLIP_CREATED, AuditEntityType.PAYSLIP, slip.getId(),
                "Payslip for " + slip.getEmployeeName() + ", " + DateText.isoMonth(slip.getPeriod()) + " started as a draft");
    }

    // ---- edit -------------------------------------------------------------------------------------------

    @Transactional
    public Payslip update(String id, PayslipUpdateInput input, String callerId) {
        PayslipEntity slip = lockedWithStatus(id, PayslipEntity.DRAFT, "Only a draft can be edited. Void an issued payslip and correct it instead.");
        List<PayslipLineEntity> lines = lineRepository.findByPayslipId(id);

        String name = input.getEmployeeName() == null ? "" : input.getEmployeeName().strip();
        if (name.isEmpty()) {
            throw ValidationException.field("employeeName", "The name is required");
        }
        String department = optionalText("department", input.getDepartment());
        String position = optionalText("position", input.getPosition());
        String codeName = optionalText("codeName", input.getCodeName());
        LocalDate joinDate = parseJoinDate(input.getJoinDate());

        Map<String, PayslipLineEntity> byId = lines.stream().collect(Collectors.toMap(PayslipLineEntity::getId, l -> l));
        List<PayslipLineInput> given = input.getLines() == null ? List.of() : input.getLines();
        Set<String> seen = new HashSet<>();
        for (PayslipLineInput line : given) {
            if (!byId.containsKey(line.getId())) {
                throw ValidationException.field("lines", "A line does not belong to this payslip. Reload it and try again.");
            }
            if (!seen.add(line.getId())) {
                throw ValidationException.field("lines", "A line is given twice");
            }
        }
        if (seen.size() != byId.size()) {
            throw ValidationException.field("lines", "Every line of the payslip must be sent. Reload it and try again.");
        }

        // Validate everything before changing anything.
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        Map<String, String> notes = new HashMap<>();
        for (PayslipLineInput line : given) {
            PayslipLineEntity entity = byId.get(line.getId());
            amounts.put(entity.getId(), parseAmount(entity, line.getAmount()));
            String note = line.getNote() == null ? "" : line.getNote().strip();
            if (!note.isEmpty()) {
                if (!entity.isAllowsNote()) {
                    throw ValidationException.field("lines", "\"" + entity.getLabel() + "\" does not take a note");
                }
                if (note.length() > MAX_NOTE_LENGTH) {
                    throw ValidationException.field("lines", "A note is at most " + MAX_NOTE_LENGTH + " characters");
                }
                notes.put(entity.getId(), note);
            }
        }
        BigDecimal income = ZERO;
        BigDecimal deduction = ZERO;
        for (PayslipLineEntity entity : lines) {
            BigDecimal amount = amounts.get(entity.getId());
            if (PayslipSide.INCOME.getValue().equals(entity.getSide())) {
                income = income.add(amount);
            } else {
                deduction = deduction.add(amount);
            }
        }
        if (income.subtract(deduction).signum() < 0) {
            throw ValidationException.field("lines", "The deductions are larger than the income - the net income would be below zero");
        }

        for (PayslipLineEntity entity : lines) {
            entity.setAmount(amounts.get(entity.getId()));
            entity.setNote(notes.get(entity.getId()));
        }
        lineRepository.saveAll(lines);
        slip.setEmployeeName(name);
        slip.setDepartment(department);
        slip.setPosition(position);
        slip.setCodeName(codeName);
        slip.setJoinDate(joinDate);
        slip.setUpdatedByUserId(callerId);
        payslipRepository.saveAndFlush(slip);

        auditLogService.record(AuditAction.PAYSLIP_UPDATED, AuditEntityType.PAYSLIP, id,
                "Payslip draft for " + slip.getEmployeeName() + ", " + DateText.isoMonth(slip.getPeriod()) + " saved");
        return toDto(slip, lines);
    }

    @Transactional
    public void delete(String id) {
        PayslipEntity slip = lockedWithStatus(id, PayslipEntity.DRAFT, "Only a draft can be deleted. An issued payslip is voided, never deleted.");
        lineRepository.deleteByPayslipId(id);
        payslipRepository.delete(slip);
        payslipRepository.flush();
        auditLogService.record(AuditAction.PAYSLIP_DELETED, AuditEntityType.PAYSLIP, id,
                "Payslip draft for " + slip.getEmployeeName() + ", " + DateText.isoMonth(slip.getPeriod()) + " deleted");
    }

    // ---- issue / void / correct -------------------------------------------------------------------------

    @Transactional
    public Payslip issue(String id, String callerId) {
        PayslipEntity slip = lockedWithStatus(id, PayslipEntity.DRAFT, "Only a draft can be issued.");
        // What is issued is what is printed from now on, company texts included.
        copyCompanyTexts(settingsService.entity(), slip);
        slip.setStatus(PayslipEntity.ISSUED);
        slip.setIssuedAt(TimestampFormat.nowUtc(clock));
        slip.setIssuedByUserId(callerId);
        slip.setUpdatedByUserId(callerId);
        payslipRepository.saveAndFlush(slip);
        auditLogService.record(AuditAction.PAYSLIP_ISSUED, AuditEntityType.PAYSLIP, id,
                "Payslip for " + slip.getEmployeeName() + ", " + DateText.isoMonth(slip.getPeriod()) + " issued");
        return toDto(slip, lineRepository.findByPayslipId(id));
    }

    /**
     * Every draft of a month through {@link #issue}, each in its own transaction: one that cannot be
     * issued is reported with its reason and the others stay issued. {@code expectedDrafts} is what the
     * person confirmed - a draft added meanwhile is not issued unseen.
     */
    public PayslipIssueAllResult issueAll(String period, int expectedDrafts, String callerId) {
        YearMonth month = parsePeriod("period", period);
        List<PayslipEntity> drafts = payslipRepository.findByPeriod(month.toString()).stream()
                .filter(p -> PayslipEntity.DRAFT.equals(p.getStatus()))
                .sorted(Comparator.comparing((PayslipEntity p) -> p.getEmployeeName().toLowerCase()))
                .toList();
        if (drafts.size() != expectedDrafts) {
            throw new ConflictException("The drafts of " + DateText.isoMonth(month.toString()) + " have changed: there are "
                    + drafts.size() + " now, not " + expectedDrafts + ". Nothing was issued. Check the list and try again.");
        }
        PayslipIssueAllResult result = new PayslipIssueAllResult(0, new ArrayList<>());
        for (PayslipEntity draft : drafts) {
            try {
                tx.executeWithoutResult(status -> issue(draft.getId(), callerId));
                result.setIssuedCount(result.getIssuedCount() + 1);
            } catch (ConflictException | BadRequestException | NotFoundException e) {
                result.addFailedItem(new PayslipIssueFailure(draft.getId(), draft.getEmployeeName(), e.getMessage()));
            } catch (RuntimeException e) {
                log.error("Could not issue payslip {}", draft.getId(), e);
                result.addFailedItem(new PayslipIssueFailure(draft.getId(), draft.getEmployeeName(), "Something went wrong. Open it and issue it there."));
            }
        }
        return result;
    }

    @Transactional
    public Payslip voidSlip(String id, String reason, String callerId) {
        String cleanReason = requireReason(reason);
        PayslipEntity slip = lockedWithStatus(id, PayslipEntity.ISSUED, "Only an issued payslip can be voided. Delete a draft instead.");
        markVoid(slip, cleanReason, callerId);
        return toDto(slip, lineRepository.findByPayslipId(id));
    }

    /** Void + a new draft for the same month, prefilled from the voided slip itself, in one transaction. */
    @Transactional
    public Payslip correct(String id, String reason, String callerId) {
        String cleanReason = requireReason(reason);
        PayslipEntity slip = lockedWithStatus(id, PayslipEntity.ISSUED, "Only an issued payslip can be corrected.");
        List<PayslipLineEntity> oldLines = lineRepository.findByPayslipId(id);
        markVoid(slip, cleanReason, callerId);

        YearMonth month = YearMonth.parse(slip.getPeriod());
        PayslipEntity draft = blankDraft(slip.getEmployeeUserId(), month, callerId);
        draft.setEmployeeName(slip.getEmployeeName());
        draft.setDepartment(slip.getDepartment());
        draft.setPosition(slip.getPosition());
        draft.setJoinDate(slip.getJoinDate());
        draft.setCodeName(slip.getCodeName());
        PayslipEntity saved = saveNew(draft, slip.getEmployeeUserId(), month);
        List<PayslipLineEntity> copies = new ArrayList<>();
        for (PayslipLineEntity old : oldLines) {
            PayslipLineEntity copy = new PayslipLineEntity();
            copy.setPayslipId(saved.getId());
            copy.setSide(old.getSide());
            copy.setPosition(old.getPosition());
            copy.setLabel(old.getLabel());
            copy.setAllowsNote(old.isAllowsNote());
            copy.setNote(old.getNote());
            copy.setAmount(old.getAmount());
            copies.add(copy);
        }
        lineRepository.saveAll(copies);
        auditCreated(saved);
        return toDto(saved, copies);
    }

    private void markVoid(PayslipEntity slip, String reason, String callerId) {
        slip.setStatus(PayslipEntity.VOID);
        slip.setVoidedAt(TimestampFormat.nowUtc(clock));
        slip.setVoidedByUserId(callerId);
        slip.setVoidReason(reason);
        slip.setUpdatedByUserId(callerId);
        // Flushed now: a replacement draft for the same month is inserted next, and the unique index only
        // lets it in once this row has left the live set.
        payslipRepository.saveAndFlush(slip);
        auditLogService.record(AuditAction.PAYSLIP_VOIDED, AuditEntityType.PAYSLIP, slip.getId(),
                "Payslip for " + slip.getEmployeeName() + ", " + DateText.isoMonth(slip.getPeriod()) + " voided: " + reason);
    }

    // ---- helpers ----------------------------------------------------------------------------------------

    private PayslipEntity lockedWithStatus(String id, String required, String conflictMessage) {
        PayslipEntity slip = payslipRepository.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Payslip not found"));
        if (!required.equals(slip.getStatus())) {
            throw new ConflictException(conflictMessage + " This payslip is " + statusWord(slip.getStatus()) + ".");
        }
        return slip;
    }

    private static String requireReason(String reason) {
        String clean = reason == null ? "" : reason.strip();
        if (clean.isEmpty()) {
            throw ValidationException.field("reason", "A reason is required");
        }
        if (clean.length() > MAX_REASON_LENGTH) {
            throw ValidationException.field("reason", "The reason is at most " + MAX_REASON_LENGTH + " characters");
        }
        return clean;
    }

    private static YearMonth parsePeriod(String field, String period) {
        try {
            if (period == null || !period.matches("\\d{4}-\\d{2}")) {
                throw new DateTimeParseException("bad", "", 0);
            }
            return YearMonth.parse(period);
        } catch (DateTimeParseException e) {
            throw ValidationException.field(field, "Give the month as YYYY-MM");
        }
    }

    /** The past is open; the future only up to the month after the hotel's current one. */
    private void requireNotTooFarAhead(YearMonth month) {
        if (month.isAfter(YearMonth.now(clock).plusMonths(1))) {
            throw ValidationException.field("period", "A payslip can be made at most one month ahead");
        }
    }

    static String optionalText(String field, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = com.sunsetbeach.util.NameText.strip(value);
        if (clean.isEmpty()) {
            return null;
        }
        if (clean.length() > MAX_FIELD_LENGTH) {
            throw ValidationException.field(field, "At most " + MAX_FIELD_LENGTH + " characters");
        }
        return clean;
    }

    static LocalDate parseJoinDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw ValidationException.field("joinDate", "Not a valid date");
        }
    }

    private static BigDecimal parseAmount(PayslipLineEntity line, String value) {
        String text = value == null ? "" : value.strip();
        String refusal = "The amount for \"" + line.getLabel() + "\" must be a number from 0 to 9,999,999.99 with at most two decimals";
        if (text.isEmpty() || text.equals("-")) {
            return ZERO;
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(text);
        } catch (NumberFormatException e) {
            throw ValidationException.field("lines", refusal);
        }
        if (amount.signum() < 0 || amount.compareTo(MAX_AMOUNT) > 0 || amount.stripTrailingZeros().scale() > 2) {
            throw ValidationException.field("lines", refusal);
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String displayName(UserEntity user) {
        String full = user.getFullName();
        return full != null && !full.isBlank() ? full.strip() : user.getName();
    }

    /** The label the hotel's own slip would use for the area; free text on the slip, so only a prefill. */
    static String departmentLabel(StaffArea area) {
        if (area == null) {
            return null;
        }
        return switch (area) {
            case ADMIN -> "Admin";
            case FRONT_OFFICE -> "Front Office";
            case MAINTENANCE -> "Maintenance";
            case HOUSEKEEPING -> "Housekeeping";
            case RESTAURANT -> "Restaurant";
            case KITCHEN -> "Kitchen";
        };
    }

    // ---- mapping ----------------------------------------------------------------------------------------

    /** The server's three totals: the one place a payslip is added up. */
    private record Totals(BigDecimal income, BigDecimal deduction) {
        BigDecimal net() {
            return income.subtract(deduction);
        }
    }

    private static Totals totals(List<PayslipLineEntity> lines) {
        BigDecimal income = ZERO;
        BigDecimal deduction = ZERO;
        for (PayslipLineEntity line : lines) {
            if (PayslipSide.INCOME.getValue().equals(line.getSide())) {
                income = income.add(line.getAmount());
            } else {
                deduction = deduction.add(line.getAmount());
            }
        }
        return new Totals(income, deduction);
    }

    private PayslipSummary summary(PayslipEntity slip, List<PayslipLineEntity> lines) {
        PayslipSummary dto = new PayslipSummary();
        dto.setId(slip.getId());
        dto.setEmployeeUserId(slip.getEmployeeUserId());
        dto.setEmployeeName(slip.getEmployeeName());
        dto.setDepartment(slip.getDepartment());
        dto.setPeriod(slip.getPeriod());
        dto.setStatus(PayslipStatus.fromValue(slip.getStatus()));
        dto.setNetIncome(PriceFormat.asDecimalString(totals(lines).net()));
        if (slip.getIssuedAt() != null) {
            dto.setIssuedAt(TimestampFormat.toUtc(slip.getIssuedAt()));
        }
        return dto;
    }

    private Payslip toDto(PayslipEntity slip, List<PayslipLineEntity> lines) {
        List<PayslipLineEntity> ordered = lines.stream()
                .sorted(Comparator.comparing((PayslipLineEntity l) -> PayslipSide.INCOME.getValue().equals(l.getSide()) ? 0 : 1)
                        .thenComparingInt(PayslipLineEntity::getPosition))
                .toList();
        Totals totals = totals(ordered);
        Payslip dto = new Payslip();
        dto.setId(slip.getId());
        dto.setEmployeeUserId(slip.getEmployeeUserId());
        dto.setPeriod(slip.getPeriod());
        dto.setEmployeeName(slip.getEmployeeName());
        dto.setDepartment(slip.getDepartment());
        dto.setPosition(slip.getPosition());
        if (slip.getJoinDate() != null) {
            dto.setJoinDate(slip.getJoinDate().toString());
        }
        dto.setCodeName(slip.getCodeName());
        dto.setTitle(slip.getTitle());
        dto.setCompanyNameTh(slip.getCompanyNameTh());
        dto.setAddressTh(slip.getAddressTh());
        dto.setAddressEn(slip.getAddressEn());
        dto.setStatus(PayslipStatus.fromValue(slip.getStatus()));
        dto.setLines(ordered.stream().map(PayslipService::lineDto).toList());
        dto.setTotalIncome(PriceFormat.asDecimalString(totals.income()));
        dto.setTotalDeduction(PriceFormat.asDecimalString(totals.deduction()));
        dto.setNetIncome(PriceFormat.asDecimalString(totals.net()));
        if (slip.getIssuedAt() != null) {
            dto.setIssuedAt(TimestampFormat.toUtc(slip.getIssuedAt()));
            dto.setIssuedByName(nameOf(slip.getIssuedByUserId()));
        }
        if (slip.getVoidedAt() != null) {
            dto.setVoidedAt(TimestampFormat.toUtc(slip.getVoidedAt()));
            dto.setVoidedByName(nameOf(slip.getVoidedByUserId()));
            dto.setVoidReason(slip.getVoidReason());
        }
        dto.setCreatedAt(TimestampFormat.toUtc(slip.getCreatedAt()));
        dto.setUpdatedAt(TimestampFormat.toUtc(slip.getUpdatedAt()));
        return dto;
    }

    private String nameOf(String userId) {
        return userId == null ? null : userRepository.findById(userId).map(UserEntity::getName).orElse(null);
    }

    private static PayslipLine lineDto(PayslipLineEntity line) {
        PayslipLine dto = new PayslipLine();
        dto.setId(line.getId());
        dto.setSide(PayslipSide.fromValue(line.getSide()));
        dto.setPosition(line.getPosition());
        dto.setLabel(line.getLabel());
        dto.setDisplayLabel(line.getNote() == null ? line.getLabel() : line.getLabel() + " (" + line.getNote() + ")");
        dto.setAllowsNote(line.isAllowsNote());
        dto.setNote(line.getNote());
        dto.setAmount(PriceFormat.asDecimalString(line.getAmount()));
        return dto;
    }
}
