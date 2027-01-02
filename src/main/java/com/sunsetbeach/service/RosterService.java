package com.sunsetbeach.service;

import com.sunsetbeach.entity.EmployeePatternEntity;
import com.sunsetbeach.entity.MedicalCertificateEntity;
import com.sunsetbeach.entity.RosterEntryEntity;
import com.sunsetbeach.entity.ShiftCodeEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ForbiddenException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.RosterCopyInput;
import com.sunsetbeach.model.RosterCopyResult;
import com.sunsetbeach.model.RosterCoverageWarning;
import com.sunsetbeach.model.RosterEmployee;
import com.sunsetbeach.model.RosterEntry;
import com.sunsetbeach.model.RosterEntryCreateInput;
import com.sunsetbeach.model.RosterMonth;
import com.sunsetbeach.model.RosterMoveInput;
import com.sunsetbeach.model.RosterReassignInput;
import com.sunsetbeach.model.RosterSwapInput;
import com.sunsetbeach.model.StaffArea;
import com.sunsetbeach.repository.EmployeePatternRepository;
import com.sunsetbeach.repository.MedicalCertificateRepository;
import com.sunsetbeach.repository.RosterEntryRepository;
import com.sunsetbeach.repository.ShiftChangeRequestRepository;
import com.sunsetbeach.repository.ShiftCodeRepository;
import com.sunsetbeach.repository.StaffAreaCoverageRuleRepository;
import com.sunsetbeach.repository.UserRepository;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The roster grid and its editing surface. A day off is the absence of a {@code RosterEntry},
 * never a row of its own - see that model's own description.
 */
@Service
public class RosterService {

    /**
     * How employees are ordered on the roster grid, the attendance screens and both exports: by name ignoring case, so
     * "admin" and "tee" do not fall behind every capital letter, with the exact spelling then the id only to make
     * the order stable.
     */
    public static final java.util.Comparator<String> EMPLOYEE_NAME_ORDER =
            String.CASE_INSENSITIVE_ORDER.thenComparing(java.util.Comparator.naturalOrder());

    private final RosterEntryRepository rosterEntryRepository;
    private final EmployeePatternRepository employeePatternRepository;
    private final ShiftCodeRepository shiftCodeRepository;
    private final StaffAreaCoverageRuleRepository staffAreaCoverageRuleRepository;
    private final UserRepository userRepository;
    private final AttendanceWorkDays attendanceWorkDays;
    private final AuditLogService auditLogService;
    private final RosterChangeTracker changeTracker;
    private final ShiftChangeRequestRepository shiftChangeRequestRepository;
    private final MedicalCertificateRepository medicalCertificateRepository;

    public RosterService(
            RosterEntryRepository rosterEntryRepository,
            EmployeePatternRepository employeePatternRepository,
            ShiftCodeRepository shiftCodeRepository,
            StaffAreaCoverageRuleRepository staffAreaCoverageRuleRepository,
            UserRepository userRepository,
            AttendanceWorkDays attendanceWorkDays,
            AuditLogService auditLogService,
            RosterChangeTracker changeTracker,
            ShiftChangeRequestRepository shiftChangeRequestRepository,
            MedicalCertificateRepository medicalCertificateRepository) {
        this.rosterEntryRepository = rosterEntryRepository;
        this.employeePatternRepository = employeePatternRepository;
        this.shiftCodeRepository = shiftCodeRepository;
        this.staffAreaCoverageRuleRepository = staffAreaCoverageRuleRepository;
        this.userRepository = userRepository;
        this.attendanceWorkDays = attendanceWorkDays;
        this.auditLogService = auditLogService;
        this.changeTracker = changeTracker;
        this.shiftChangeRequestRepository = shiftChangeRequestRepository;
        this.medicalCertificateRepository = medicalCertificateRepository;
    }

    @Transactional(readOnly = true)
    public List<RosterEmployee> listEmployees() {
        // staffArea is read straight off User now - see that field's own openapi.yaml
        // description - not joined from EmployeePattern, which no longer carries its own copy.
        return userRepository.findAll().stream()
                .filter(UserEntity::isActive)
                .map(RosterService::toEmployeeDto)
                // name, not email: the roster's whole reason for existing is a grid with
                // someone to point at, and a no-login account (see UserCreateInput) has no
                // email to sort by at all.
                .sorted(java.util.Comparator.comparing(RosterEmployee::getName, EMPLOYEE_NAME_ORDER).thenComparing(RosterEmployee::getId))
                .toList();
    }

    /**
     * The people on a month's grid: the active ones plus anyone deactivated who still has an entry
     * or a live punch in the month - the same set both exports list ({@code
     * RosterExportService#exportEmployeeIds}), so the screen and the files never disagree about
     * who worked. Those rows come back {@code active = false}; the screen shows them greyed out
     * and offers no way to assign them a shift ({@link #requireActiveEmployee} refuses it anyway).
     */
    private List<RosterEmployee> listEmployeesForMonth(List<RosterEntryEntity> monthEntries, YearMonth ym) {
        java.util.Set<String> extraIds = monthEntries.stream().map(RosterEntryEntity::getEmployeeUserId).collect(Collectors.toCollection(java.util.HashSet::new));
        extraIds.addAll(attendanceWorkDays.forEveryone(ym.atDay(1), ym.atEndOfMonth()).keySet());
        return userRepository.findAll().stream()
                .filter(u -> u.isActive() || extraIds.contains(u.getId()))
                .map(RosterService::toEmployeeDto)
                .sorted(java.util.Comparator.comparing(RosterEmployee::getName, EMPLOYEE_NAME_ORDER).thenComparing(RosterEmployee::getId))
                .toList();
    }

    /**
     * A shift is never assigned to a deactivated employee, whichever door it comes through - the
     * manual gestures here, {@link #generateMonth}, and both Excel imports. Their past entries stay
     * (the history is still true) and can still be deleted; nothing new is written for them.
     */
    static void requireActiveEmployee(UserEntity employee) {
        if (!employee.isActive()) {
            throw new BadRequestException(employee.getName() + " is deactivated - a shift can't be assigned to them");
        }
    }

    /**
     * The one definition of "this entry counts toward its department's coverage": a worked shift code of an
     * active employee who has a department. The month grid's warnings and the shift-request coverage figures
     * both use it, so the two can never disagree about who is working.
     */
    public static boolean countsTowardCoverage(ShiftCodeEntity shiftCode, UserEntity employee) {
        return shiftCode != null && shiftCode.isCountsAsWorked() && employee != null && employee.isActive() && employee.getStaffArea() != null;
    }

    static RosterEmployee toEmployeeDto(UserEntity u) {
        RosterEmployee dto = new RosterEmployee(u.getId(), u.getName(), u.isActive());
        dto.setEmail(u.getEmail());
        if (u.getStaffArea() != null) {
            dto.staffArea(u.getStaffArea());
        }
        return dto;
    }

    @Transactional(readOnly = true)
    public RosterMonth getMonth(int year, int month) {
        YearMonth ym = HotelDay.requireSensibleMonth(year, month);
        List<RosterEntryEntity> entities = rosterEntryRepository.findByDateBetween(ym.atDay(1), ym.atEndOfMonth());
        return buildMonth(year, month, entities);
    }

    @Transactional(readOnly = true)
    public List<RosterEntry> getMyRoster(String employeeUserId, int year, int month) {
        YearMonth ym = HotelDay.requireSensibleMonth(year, month);
        List<RosterEntryEntity> entities = rosterEntryRepository.findByEmployeeUserIdAndDateBetween(employeeUserId, ym.atDay(1), ym.atEndOfMonth());
        Map<String, UserEntity> employees = resolveUsers(entities.stream().map(RosterEntryEntity::getEmployeeUserId).distinct().toList());
        Map<String, ShiftCodeEntity> shiftCodes = resolveShiftCodes(entities);
        return entities.stream().map(e -> toDto(e, employees.get(e.getEmployeeUserId()), shiftCodes.get(e.getShiftCodeId()), null)).toList();
    }

    /**
     * Fills every blank date in the month for every employee who has a pattern - never
     * overwrites an existing entry, which is what makes this safe to run again (after adding a
     * new employee's pattern partway through setting a month up) without disturbing anything
     * already hand-edited.
     */
    @Transactional
    public RosterMonth generateMonth(int year, int month, String actorUserId) {
        YearMonth ym = HotelDay.requireSensibleMonth(year, month);
        List<EmployeePatternEntity> patterns = employeePatternRepository.findAll();
        List<RosterEntryEntity> existing = rosterEntryRepository.findByDateBetween(ym.atDay(1), ym.atEndOfMonth());
        java.util.Set<String> occupied =
                existing.stream().map(e -> e.getEmployeeUserId() + "|" + e.getDate()).collect(Collectors.toSet());

        Map<String, UserEntity> patternEmployees = resolveUsers(patterns.stream().map(EmployeePatternEntity::getEmployeeUserId).distinct().toList());
        int created = 0;
        int skippedSickLeave = 0;
        for (EmployeePatternEntity pattern : patterns) {
            UserEntity patternEmployee = patternEmployees.get(pattern.getEmployeeUserId());
            if (pattern.getDefaultShiftCodeId() == null || patternEmployee == null || !patternEmployee.isActive()) {
                continue;
            }
            // Retiring refuses a code an active employee's pattern uses; this is one of somebody who came back since.
            ShiftCodeEntity patternCode = shiftCodeRepository.findById(pattern.getDefaultShiftCodeId()).orElseThrow();
            if (isRetired(patternCode)) {
                continue;
            }
            List<ShiftCodeEntity> versions = shiftCodeRepository.findByStaffAreaAndCode(patternCode.getStaffArea(), patternCode.getCode());
            boolean sickCode = isSickLeaveCode(pattern.getDefaultShiftCodeId());
            for (LocalDate date = ym.atDay(1); !date.isAfter(ym.atEndOfMonth()); date = date.plusDays(1)) {
                if (date.getDayOfWeek().name().equals(pattern.getWeeklyDayOff().name())) {
                    continue;
                }
                String key = pattern.getEmployeeUserId() + "|" + date;
                if (occupied.contains(key)) {
                    continue;
                }
                ShiftCodeEntity onDay = versionInForce(versions, date);
                if (sickCode || onDay != null && onDay.isRequiresCertificate()) {
                    skippedSickLeave++;
                    continue;
                }
                RosterEntryEntity entry = new RosterEntryEntity();
                entry.setEmployeeUserId(pattern.getEmployeeUserId());
                entry.setDate(date);
                entry.setShiftCodeId((onDay == null ? patternCode : onDay).getId());
                entry.setCreatedByUserId(actorUserId);
                rosterEntryRepository.save(entry);
                occupied.add(key);
                created++;
            }
        }
        rosterEntryRepository.flush();

        auditLogService.record(
                AuditAction.ROSTER_MONTH_GENERATED, AuditEntityType.ROSTER_ENTRY, null,
                "Generated " + DateText.month(ym) + " roster from patterns: " + created + " entr" + (created == 1 ? "y" : "ies") + " created"
                        + (skippedSickLeave > 0 ? ", " + skippedSickLeave + " sick day" + (skippedSickLeave == 1 ? "" : "s") + " not generated" : ""));

        return getMonth(year, month).skippedSickLeave(skippedSickLeave);
    }

    /**
     * A pattern can't be saved with a sick-leave code, but an older one may have it. The code's current version counts
     * too: the flag may have been turned on after the pattern was saved against an earlier version.
     */
    private boolean isSickLeaveCode(String shiftCodeId) {
        ShiftCodeEntity code = shiftCodeRepository.findById(shiftCodeId).orElseThrow(() -> new NotFoundException("Shift code not found"));
        return code.isRequiresCertificate()
                || shiftCodeRepository.findByStaffAreaAndCodeAndActiveTrue(code.getStaffArea(), code.getCode())
                        .map(ShiftCodeEntity::isRequiresCertificate)
                        .orElse(false);
    }

    /**
     * The one rule for the manual gestures: an entry (moved, given away, swapped) or a code being assigned that
     * needs a medical certificate is sick leave, which only ADMIN and the HR job function handle. Without it a
     * manager could record or shift sick leave around {@code POST /roster/medical-leave}.
     */
    private static void requireMayHandleSickLeave(boolean sickLeaveAllowed, ShiftCodeEntity... codes) {
        if (sickLeaveAllowed) {
            return;
        }
        for (ShiftCodeEntity code : codes) {
            if (code.isRequiresCertificate()) {
                throw new ForbiddenException("Only the HR director and administrators can add, move or remove sick leave");
            }
        }
    }

    /** A retired code (no version of it in use) is on old days only. An older version of a code in use is not retired. */
    private boolean isRetired(ShiftCodeEntity code) {
        return !code.isActive() && shiftCodeRepository.findByStaffAreaAndCodeAndActiveTrue(code.getStaffArea(), code.getCode()).isEmpty();
    }

    private void requireNotRetired(ShiftCodeEntity code) {
        if (isRetired(code)) {
            throw new BadRequestException(code.getCode() + " is retired. Choose another code, or bring it back on the Shift codes page.");
        }
    }

    private ShiftCodeEntity codeOf(RosterEntryEntity entry) {
        return shiftCodeRepository.findById(entry.getShiftCodeId()).orElseThrow(() -> new NotFoundException("Shift code not found"));
    }

    @Transactional
    public RosterEntry createEntry(RosterEntryCreateInput input, String actorUserId) {
        return createEntry(input, actorUserId, true);
    }

    @Transactional
    public RosterEntry createEntry(RosterEntryCreateInput input, String actorUserId, boolean sickLeaveAllowed) {
        UserEntity employee = userRepository.findById(input.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        requireActiveEmployee(employee);
        ShiftCodeEntity chosen = shiftCodeRepository.findById(input.getShiftCodeId()).orElseThrow(() -> new NotFoundException("Shift code not found"));
        requireNotRetired(chosen);
        LocalDate date = LocalDate.parse(input.getDate());
        ShiftCodeEntity shiftCode = shiftCodeRepository.versionOn(chosen, date);
        requireMayHandleSickLeave(sickLeaveAllowed, chosen, shiftCode);
        rosterEntryRepository.findByEmployeeUserIdAndDate(employee.getId(), date).ifPresent(e -> {
            throw new BadRequestException("This employee already has an entry on this date");
        });

        RosterEntryEntity saved = insert(employee.getId(), date, shiftCode.getId(), input.getNote().orElse(null), actorUserId);
        changeTracker.record(saved.getEmployeeUserId(), saved.getDate(), null);

        auditLogService.record(
                AuditAction.ROSTER_ENTRY_CREATED, AuditEntityType.ROSTER_ENTRY, saved.getId(),
                "Scheduled " + employee.getName() + " for shift " + shiftCode.getCode() + " on " + DateText.date(date));

        return withOverlapWarning(toDto(saved, employee, shiftCode, null), saved, shiftCode);
    }

    private RosterEntryEntity insert(String employeeUserId, LocalDate date, String shiftCodeId, String note, String actorUserId) {
        RosterEntryEntity entity = new RosterEntryEntity();
        entity.setEmployeeUserId(employeeUserId);
        entity.setDate(date);
        entity.setShiftCodeId(shiftCodeId);
        entity.setNote(note);
        entity.setCreatedByUserId(actorUserId);
        return rosterEntryRepository.saveAndFlush(entity);
    }

    @Transactional
    public void deleteEntry(String id) {
        deleteEntry(id, true, true);
    }

    /**
     * @param mayDeleteAny     MANAGER and above: an ordinary entry may be removed. False for the HR director below
     *                         MANAGER, who may only take back sick leave.
     * @param sickLeaveAllowed ADMIN or HR: an entry whose code needs a medical certificate may be removed. A
     *                         certificate covering the day stays.
     */
    @Transactional
    public void deleteEntry(String id, boolean mayDeleteAny, boolean sickLeaveAllowed) {
        RosterEntryEntity entity = rosterEntryRepository.findById(id).orElseThrow(() -> new NotFoundException("Entry not found"));
        ShiftCodeEntity code = codeOf(entity);
        if (!mayDeleteAny && !code.isRequiresCertificate()) {
            throw new ForbiddenException("The HR director can only remove sick leave - an entry whose code needs a medical certificate");
        }
        requireMayHandleSickLeave(sickLeaveAllowed, code);
        if (entity.isLocked()) {
            throw new BadRequestException("This entry is locked");
        }
        String summary = code.isRequiresCertificate()
                ? "Removed " + userRepository.findById(entity.getEmployeeUserId()).map(UserEntity::getName).orElse("an employee") + "'s "
                        + code.getCode() + " on " + DateText.date(entity.getDate())
                : "Removed a roster entry";
        changeTracker.record(entity.getEmployeeUserId(), entity.getDate(), entity.getShiftCodeId());
        rosterEntryRepository.delete(entity);
        auditLogService.record(AuditAction.ROSTER_ENTRY_DELETED, AuditEntityType.ROSTER_ENTRY, id, summary);
    }

    /** What {@link #recordMedicalLeave} did, day by day; {@code unlocked} are the replaced days that were locked. */
    public record MedicalLeaveDays(List<LocalDate> created, List<LocalDate> replaced, List<LocalDate> unchanged, List<LocalDate> unlocked) {}

    /** The ids of the entries {@link #recordMedicalLeave} is about to replace. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<String> entriesMedicalLeaveReplaces(String employeeUserId, LocalDate from, LocalDate to, ShiftCodeEntity code) {
        List<RosterEntryEntity> entries = rosterEntryRepository.findByEmployeeUserIdAndDateBetween(employeeUserId, from, to);
        Map<String, ShiftCodeEntity> codes = resolveShiftCodes(entries);
        return entries.stream().filter(e -> !isAlready(codes.get(e.getShiftCodeId()), code)).map(RosterEntryEntity::getId).toList();
    }

    /**
     * Makes every day of {@code [from, to]} the given certificate code, as the manual gestures would, one by one:
     * a free day gets an entry, any other entry is removed and replaced, a day already carrying the code is left
     * as it is. A locked entry is replaced too - illness is a fact, like a room block - and reported as such. The
     * caller has checked the employee, the code and who is asking, and records the one audit entry for the period.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public MedicalLeaveDays recordMedicalLeave(String employeeUserId, LocalDate from, LocalDate to, String shiftCodeId, String actorUserId) {
        requireActiveEmployee(userRepository.findById(employeeUserId).orElseThrow(() -> new NotFoundException("Employee not found")));
        ShiftCodeEntity code = shiftCodeRepository.findById(shiftCodeId).orElseThrow(() -> new NotFoundException("Shift code not found"));
        List<RosterEntryEntity> entries = rosterEntryRepository.findByEmployeeUserIdAndDateBetween(employeeUserId, from, to);
        Map<String, ShiftCodeEntity> codes = resolveShiftCodes(entries);
        Map<LocalDate, RosterEntryEntity> byDate = entries.stream().collect(Collectors.toMap(RosterEntryEntity::getDate, e -> e));

        MedicalLeaveDays days = new MedicalLeaveDays(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            RosterEntryEntity existing = byDate.get(date);
            if (existing != null && isAlready(codes.get(existing.getShiftCodeId()), code)) {
                days.unchanged().add(date);
                continue;
            }
            changeTracker.record(employeeUserId, date, existing == null ? null : existing.getShiftCodeId());
            if (existing == null) {
                days.created().add(date);
            } else {
                days.replaced().add(date);
                if (existing.isLocked()) {
                    days.unlocked().add(date);
                }
                rosterEntryRepository.delete(existing);
                // One entry per employee and day: the old one has to be gone before the new one is written.
                rosterEntryRepository.flush();
            }
            ShiftCodeEntity onDay = shiftCodeRepository.versionOn(code, date);
            insert(employeeUserId, date, (onDay.isRequiresCertificate() ? onDay : code).getId(), null, actorUserId);
        }
        return days;
    }

    /** The same code - this version of it, or another version of the same code that also needs a certificate. */
    private static boolean isAlready(ShiftCodeEntity existing, ShiftCodeEntity wanted) {
        return existing != null
                && (existing.getId().equals(wanted.getId())
                        || (existing.isRequiresCertificate() && existing.getCode().equals(wanted.getCode())));
    }

    /** After a change of date: the same code, in the version whose hours apply on the new day. */
    private void putOnItsDay(RosterEntryEntity entry, boolean sickLeaveAllowed) {
        ShiftCodeEntity onDay = shiftCodeRepository.versionOn(codeOf(entry), entry.getDate());
        requireMayHandleSickLeave(sickLeaveAllowed, onDay);
        entry.setShiftCodeId(onDay.getId());
    }

    /** The drag-to-another-date gesture - same employee, new date. */
    @Transactional
    public RosterEntry moveEntry(String id, RosterMoveInput input, String actorUserId) {
        return moveEntry(id, input, actorUserId, true);
    }

    @Transactional
    public RosterEntry moveEntry(String id, RosterMoveInput input, String actorUserId, boolean sickLeaveAllowed) {
        RosterEntryEntity entity = rosterEntryRepository.findById(id).orElseThrow(() -> new NotFoundException("Entry not found"));
        requireMayHandleSickLeave(sickLeaveAllowed, codeOf(entity));
        if (entity.isLocked()) {
            throw new BadRequestException("This entry is locked");
        }
        LocalDate targetDate = LocalDate.parse(input.getDate());
        if (!targetDate.equals(entity.getDate())) {
            requireActiveEmployee(userRepository.findById(entity.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found")));
            rosterEntryRepository.findByEmployeeUserIdAndDate(entity.getEmployeeUserId(), targetDate).ifPresent(e -> {
                throw new BadRequestException("This employee already has an entry on the target date");
            });
        }
        LocalDate originalDate = entity.getDate();
        if (!targetDate.equals(originalDate)) {
            changeTracker.record(entity.getEmployeeUserId(), originalDate, entity.getShiftCodeId());
            changeTracker.record(entity.getEmployeeUserId(), targetDate, null);
        }
        entity.setDate(targetDate);
        putOnItsDay(entity, sickLeaveAllowed);
        RosterEntryEntity saved = rosterEntryRepository.saveAndFlush(entity);

        UserEntity employee = userRepository.findById(saved.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        ShiftCodeEntity shiftCode = shiftCodeRepository.findById(saved.getShiftCodeId()).orElseThrow(() -> new NotFoundException("Shift code not found"));
        auditLogService.record(
                AuditAction.ROSTER_ENTRY_MOVED, AuditEntityType.ROSTER_ENTRY, saved.getId(),
                "Moved " + employee.getName() + "'s " + shiftCode.getCode() + " shift from " + DateText.date(originalDate) + " to " + DateText.date(targetDate));

        return withOverlapWarning(toDto(saved, employee, shiftCode, null), saved, shiftCode);
    }

    /**
     * The drag-onto-a-different-person's-empty-cell gesture. Crosses {@code StaffArea} freely -
     * covering another area for a day is a normal, wanted operation here (the source spreadsheet
     * itself notes a Restaurant employee covering Housekeeping for two days), unlike the
     * booking/spa swaps' same-type restriction, which exists only because of a frozen price or
     * duration that has no equivalent here.
     */
    @Transactional
    public RosterEntry reassignEntry(String id, RosterReassignInput input, String actorUserId) {
        return reassignEntry(id, input, actorUserId, true);
    }

    @Transactional
    public RosterEntry reassignEntry(String id, RosterReassignInput input, String actorUserId, boolean sickLeaveAllowed) {
        RosterEntryEntity entity = rosterEntryRepository.findById(id).orElseThrow(() -> new NotFoundException("Entry not found"));
        requireMayHandleSickLeave(sickLeaveAllowed, codeOf(entity));
        if (entity.isLocked()) {
            throw new BadRequestException("This entry is locked");
        }
        UserEntity targetEmployee = userRepository.findById(input.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        if (!targetEmployee.getId().equals(entity.getEmployeeUserId())) {
            requireActiveEmployee(targetEmployee);
            rosterEntryRepository.findByEmployeeUserIdAndDate(targetEmployee.getId(), entity.getDate()).ifPresent(e -> {
                throw new BadRequestException("The target employee already has an entry on this date");
            });
        }

        UserEntity originalEmployee = userRepository.findById(entity.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        if (!targetEmployee.getId().equals(originalEmployee.getId())) {
            changeTracker.record(originalEmployee.getId(), entity.getDate(), entity.getShiftCodeId());
            changeTracker.record(targetEmployee.getId(), entity.getDate(), null);
        }
        entity.setEmployeeUserId(targetEmployee.getId());
        RosterEntryEntity saved = rosterEntryRepository.saveAndFlush(entity);

        ShiftCodeEntity shiftCode = shiftCodeRepository.findById(saved.getShiftCodeId()).orElseThrow(() -> new NotFoundException("Shift code not found"));
        auditLogService.record(
                AuditAction.ROSTER_ENTRY_REASSIGNED, AuditEntityType.ROSTER_ENTRY, saved.getId(),
                "Gave " + originalEmployee.getName() + "'s " + shiftCode.getCode() + " shift on " + DateText.date(saved.getDate()) + " to "
                        + targetEmployee.getName());

        return withOverlapWarning(toDto(saved, targetEmployee, shiftCode, null), saved, shiftCode);
    }

    /**
     * The drag-onto-another-person's-occupied-cell gesture: this entry's {@code (date,
     * shiftCodeId)} trades with the other one's. Unlike the booking room swap or the spa table
     * swap, this needs no SERIALIZABLE write and no deferred constraint - a person's own
     * calendar dates aren't a resource a third party can be contending for the way a room unit
     * or a spa table is (nobody else is fighting to be scheduled on "Tuesday for employee A"),
     * so an ordinary two-row update inside one transaction is enough. Do not add SERIALIZABLE or
     * a deferred-constraint dance here "to match the other two swaps" - the resource shape that
     * required it there doesn't exist here, and adding it back would be solving a problem this
     * table doesn't have.
     */
    @Transactional
    public RosterEntry swapEntries(String id, RosterSwapInput input, String actorUserId) {
        return swapEntries(id, input, actorUserId, true);
    }

    @Transactional
    public RosterEntry swapEntries(String id, RosterSwapInput input, String actorUserId, boolean sickLeaveAllowed) {
        if (id.equals(input.getOtherEntryId())) {
            throw new BadRequestException("Can't swap an entry with itself");
        }
        RosterEntryEntity entity = rosterEntryRepository.findById(id).orElseThrow(() -> new NotFoundException("Entry not found"));
        RosterEntryEntity other = rosterEntryRepository.findById(input.getOtherEntryId()).orElseThrow(() -> new NotFoundException("Other entry not found"));
        requireMayHandleSickLeave(sickLeaveAllowed, codeOf(entity), codeOf(other));
        if (entity.isLocked() || other.isLocked()) {
            throw new BadRequestException("One of these entries is locked");
        }
        // Each person ends up with the other's date and code, so both have to be assignable.
        if (!entity.getEmployeeUserId().equals(other.getEmployeeUserId())) {
            requireActiveEmployee(userRepository.findById(entity.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found")));
            requireActiveEmployee(userRepository.findById(other.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found")));
        }
        if (rosterEntryRepository.findByEmployeeUserIdAndDate(entity.getEmployeeUserId(), other.getDate()).filter(e -> !e.getId().equals(entity.getId())).isPresent()
                || rosterEntryRepository.findByEmployeeUserIdAndDate(other.getEmployeeUserId(), entity.getDate()).filter(e -> !e.getId().equals(other.getId())).isPresent()) {
            throw new BadRequestException("One of these employees already has an entry on the other's date");
        }

        // Four employee-days change hands; each remembers what it was. When both entries are one person's, the
        // two dates simply trade codes.
        boolean samePerson = entity.getEmployeeUserId().equals(other.getEmployeeUserId());
        changeTracker.record(entity.getEmployeeUserId(), entity.getDate(), entity.getShiftCodeId());
        changeTracker.record(entity.getEmployeeUserId(), other.getDate(), samePerson ? other.getShiftCodeId() : null);
        changeTracker.record(other.getEmployeeUserId(), other.getDate(), other.getShiftCodeId());
        changeTracker.record(other.getEmployeeUserId(), entity.getDate(), samePerson ? entity.getShiftCodeId() : null);

        LocalDate entityOriginalDate = entity.getDate();
        String entityOriginalShiftCodeId = entity.getShiftCodeId();
        String entityOriginalNote = entity.getNote();
        LocalDate otherOriginalDate = other.getDate();
        String otherOriginalShiftCodeId = other.getShiftCodeId();
        String otherOriginalNote = other.getNote();

        entity.setDate(otherOriginalDate);
        entity.setShiftCodeId(otherOriginalShiftCodeId);
        entity.setNote(otherOriginalNote);
        putOnItsDay(entity, sickLeaveAllowed);
        rosterEntryRepository.saveAndFlush(entity);

        other.setDate(entityOriginalDate);
        other.setShiftCodeId(entityOriginalShiftCodeId);
        other.setNote(entityOriginalNote);
        putOnItsDay(other, sickLeaveAllowed);
        rosterEntryRepository.saveAndFlush(other);

        UserEntity entityEmployee = userRepository.findById(entity.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        UserEntity otherEmployee = userRepository.findById(other.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        auditLogService.record(
                AuditAction.ROSTER_ENTRIES_SWAPPED, AuditEntityType.ROSTER_ENTRY, entity.getId(),
                "Swapped days with " + otherEmployee.getName() + ": now " + DateText.date(entity.getDate()));
        auditLogService.record(
                AuditAction.ROSTER_ENTRIES_SWAPPED, AuditEntityType.ROSTER_ENTRY, other.getId(),
                "Swapped days with " + entityEmployee.getName() + ": now " + DateText.date(other.getDate()));

        ShiftCodeEntity shiftCode = shiftCodeRepository.findById(entity.getShiftCodeId()).orElseThrow(() -> new NotFoundException("Shift code not found"));
        return withOverlapWarning(toDto(entity, entityEmployee, shiftCode, null), entity, shiftCode);
    }

    @Transactional
    public RosterEntry setLocked(String id, boolean locked) {
        RosterEntryEntity entity = rosterEntryRepository.findById(id).orElseThrow(() -> new NotFoundException("Entry not found"));
        entity.setLocked(locked);
        RosterEntryEntity saved = rosterEntryRepository.saveAndFlush(entity);

        UserEntity employee = userRepository.findById(saved.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        ShiftCodeEntity shiftCode = shiftCodeRepository.findById(saved.getShiftCodeId()).orElseThrow(() -> new NotFoundException("Shift code not found"));
        auditLogService.record(
                AuditAction.ROSTER_ENTRY_LOCKED_CHANGED, AuditEntityType.ROSTER_ENTRY, saved.getId(),
                (locked ? "Locked" : "Unlocked") + " " + employee.getName() + "'s " + shiftCode.getCode() + " shift on " + DateText.date(saved.getDate()));

        return toDto(saved, employee, shiftCode, null);
    }

    /**
     * {@code POST /roster/copy} - see that operation's description for the rules. The working
     * path for a month nobody has patterns for: {@link #generateMonth} needs an
     * {@code EmployeePattern} per person, this only needs a roster that was already worked.
     *
     * <p>Copied by weekday: the source is cut to whole weeks ({@code period}) and each target date
     * reads {@code sourceFrom + ((target - sourceFrom) mod period)}, which always lands on the same
     * weekday. Copying by day of the month instead would move everyone's weekly day off to a
     * different weekday every month.
     */
    @Transactional
    public RosterCopyResult copyMonth(RosterCopyInput input, String actorUserId) {
        YearMonth target = HotelDay.requireSensibleMonth(input.getYear(), input.getMonth());
        LocalDate targetStart = target.atDay(1);
        LocalDate targetEnd = target.atEndOfMonth();

        LocalDate sourceFrom;
        LocalDate sourceTo;
        if (input.getSourceFrom() == null && input.getSourceTo() == null) {
            YearMonth previous = target.minusMonths(1);
            sourceFrom = previous.atDay(1);
            sourceTo = previous.atEndOfMonth();
        } else if (input.getSourceFrom() == null || input.getSourceTo() == null) {
            throw new BadRequestException("Give both sourceFrom and sourceTo, or neither");
        } else {
            sourceFrom = LocalDate.parse(input.getSourceFrom());
            sourceTo = LocalDate.parse(input.getSourceTo());
        }
        long sourceDays = ChronoUnit.DAYS.between(sourceFrom, sourceTo) + 1;
        if (sourceDays < 7) {
            throw new BadRequestException("The source range must cover at least 7 days, so every weekday has something to copy from");
        }
        if (!sourceFrom.isAfter(targetEnd) && !sourceTo.isBefore(targetStart)) {
            throw new BadRequestException("The source range can't overlap the month being filled");
        }
        int period = (int) (sourceDays / 7) * 7;
        LocalDate usedSourceTo = sourceFrom.plusDays(period - 1L);

        Map<String, UserEntity> activeEmployees = userRepository.findAll().stream()
                .filter(UserEntity::isActive)
                .collect(Collectors.toMap(UserEntity::getId, u -> u));
        Map<String, Map<LocalDate, RosterEntryEntity>> sourceByEmployee = rosterEntryRepository.findByDateBetween(sourceFrom, usedSourceTo).stream()
                .filter(e -> activeEmployees.containsKey(e.getEmployeeUserId()))
                .collect(Collectors.groupingBy(RosterEntryEntity::getEmployeeUserId, Collectors.toMap(RosterEntryEntity::getDate, e -> e, (a, b) -> a)));
        java.util.Set<String> occupied = rosterEntryRepository.findByDateBetween(targetStart, targetEnd).stream()
                .map(e -> e.getEmployeeUserId() + "|" + e.getDate())
                .collect(Collectors.toSet());

        // Every version of every code, so a copied entry can be re-pointed to the version in force
        // on its new date (ShiftCodeService#createVersion) rather than keep last month's terms.
        Map<String, ShiftCodeEntity> codesById = shiftCodeRepository.findAll().stream().collect(Collectors.toMap(ShiftCodeEntity::getId, c -> c));
        Map<String, List<ShiftCodeEntity>> versionsByKey =
                codesById.values().stream().collect(Collectors.groupingBy(RosterService::versionKey));

        int created = 0;
        int skippedExisting = 0;
        int skippedNoCurrentCode = 0;
        int skippedSickLeave = 0;
        for (Map.Entry<String, Map<LocalDate, RosterEntryEntity>> employee : sourceByEmployee.entrySet()) {
            for (LocalDate date = targetStart; !date.isAfter(targetEnd); date = date.plusDays(1)) {
                LocalDate sourceDate = sourceFrom.plusDays(Math.floorMod(ChronoUnit.DAYS.between(sourceFrom, date), period));
                RosterEntryEntity source = employee.getValue().get(sourceDate);
                if (source == null) {
                    continue; // a day off stays a day off
                }
                if (occupied.contains(employee.getKey() + "|" + date)) {
                    skippedExisting++;
                    continue;
                }
                ShiftCodeEntity sourceCode = codesById.get(source.getShiftCodeId());
                ShiftCodeEntity code = sourceCode == null ? null : versionInForce(versionsByKey.get(versionKey(sourceCode)), date);
                if (code == null) {
                    skippedNoCurrentCode++;
                    continue;
                }
                // Illness does not repeat by weekday - whoever copies, sick leave is not carried into a new month.
                if (sourceCode.isRequiresCertificate() || code.isRequiresCertificate()) {
                    skippedSickLeave++;
                    continue;
                }
                RosterEntryEntity entry = new RosterEntryEntity();
                entry.setEmployeeUserId(employee.getKey());
                entry.setDate(date);
                entry.setShiftCodeId(code.getId());
                entry.setCreatedByUserId(actorUserId);
                rosterEntryRepository.save(entry);
                occupied.add(employee.getKey() + "|" + date);
                created++;
            }
        }
        rosterEntryRepository.flush();

        auditLogService.record(
                AuditAction.ROSTER_MONTH_COPIED, AuditEntityType.ROSTER_ENTRY, null,
                "Copied " + DateText.date(sourceFrom) + " to " + DateText.date(usedSourceTo) + " into the " + DateText.month(target) + " roster: " + created + " entr" + (created == 1 ? "y" : "ies")
                        + " created, " + skippedExisting + " existing left alone, " + skippedNoCurrentCode + " without a current code skipped, " + skippedSickLeave + " sick leave not copied");

        return new RosterCopyResult(
                getMonth(target.getYear(), target.getMonthValue()), sourceFrom.toString(), usedSourceTo.toString(), created, skippedExisting, skippedNoCurrentCode, skippedSickLeave);
    }

    private static String versionKey(ShiftCodeEntity code) {
        return (code.getStaffArea() == null ? "" : code.getStaffArea().getValue()) + "|" + code.getCode();
    }

    /** The version starting latest on or before {@code date}, or {@code null} if every version starts after it or the code is retired. */
    private static ShiftCodeEntity versionInForce(List<ShiftCodeEntity> versions, LocalDate date) {
        if (versions.stream().noneMatch(ShiftCodeEntity::isActive)) {
            return null; // retired
        }
        return versions.stream()
                .filter(v -> !v.getEffectiveFrom().isAfter(date))
                .max(java.util.Comparator.comparing(ShiftCodeEntity::getEffectiveFrom))
                .orElse(null);
    }

    private RosterMonth buildMonth(int year, int month, List<RosterEntryEntity> entities) {
        Map<String, UserEntity> employees = resolveUsers(entities.stream().map(RosterEntryEntity::getEmployeeUserId).distinct().toList());
        Map<String, ShiftCodeEntity> shiftCodes = resolveShiftCodes(entities);

        // At most one waiting shift request per entry (a partial unique index); the grid shows a marker on it.
        Map<String, com.sunsetbeach.entity.ShiftChangeRequestEntity> pendingByEntry = entities.isEmpty()
                ? Map.of()
                : shiftChangeRequestRepository.findByRosterEntryIdInAndStatus(entities.stream().map(RosterEntryEntity::getId).toList(), "PENDING").stream()
                        .collect(Collectors.toMap(com.sunsetbeach.entity.ShiftChangeRequestEntity::getRosterEntryId, r -> r, (a, b) -> a));
        // The certificates of the month in one query, and only when some entry could have one. Newest first.
        boolean anyNeedsCertificate = entities.stream().anyMatch(e -> shiftCodes.get(e.getShiftCodeId()).isRequiresCertificate());
        List<MedicalCertificateEntity> certificates = anyNeedsCertificate
                ? medicalCertificateRepository.findOverlapping(YearMonth.of(year, month).atDay(1), YearMonth.of(year, month).atEndOfMonth())
                : List.of();
        List<RosterEntry> entryDtos = entities.stream().map(e -> {
            RosterEntry dto = toDto(e, employees.get(e.getEmployeeUserId()), shiftCodes.get(e.getShiftCodeId()), null);
            if (shiftCodes.get(e.getShiftCodeId()).isRequiresCertificate()) {
                certificates.stream()
                        .filter(c -> c.getEmployeeUserId().equals(e.getEmployeeUserId()) && c.covers(e.getDate()))
                        .findFirst()
                        .ifPresent(c -> dto.certificateId(c.getId()));
            }
            com.sunsetbeach.entity.ShiftChangeRequestEntity pending = pendingByEntry.get(e.getId());
            if (pending != null) {
                dto.pendingShiftRequestId(pending.getId()).pendingShiftRequestType(com.sunsetbeach.model.ShiftChangeRequestType.fromValue(pending.getType()));
            }
            return dto;
        }).toList();
        List<RosterEmployee> employeeDtos = listEmployeesForMonth(entities, YearMonth.of(year, month));

        // Coverage: a countsAsWorked entry counts toward the area of the *employee* it belongs to
        // (User.staffArea), the same department the grid groups that person's row under - and,
        // like the grid's own Working total, only for active employees. It used to read the area
        // off the shift code instead, which a shared code (OP, PH, 7, 12, ... - staffArea null,
        // see ShiftCode's own description) doesn't have: every entry using one was excluded from
        // every area, so a roster built on shared codes showed 0/N coverage on every day. A code's
        // area only says where that code is defined; the person is who's actually working where.
        Map<String, Integer> workingCountByAreaDate = new HashMap<>();
        for (RosterEntryEntity e : entities) {
            ShiftCodeEntity shiftCode = shiftCodes.get(e.getShiftCodeId());
            UserEntity employee = employees.get(e.getEmployeeUserId());
            if (countsTowardCoverage(shiftCode, employee)) {
                String key = employee.getStaffArea().name() + "|" + e.getDate();
                workingCountByAreaDate.merge(key, 1, Integer::sum);
            }
        }
        Map<StaffArea, Integer> minimumByArea = staffAreaCoverageRuleRepository.findAll().stream()
                .collect(Collectors.toMap(r -> r.getStaffArea(), r -> r.getMinimumWorking()));

        List<RosterCoverageWarning> warnings = new ArrayList<>();
        YearMonth ym = HotelDay.requireSensibleMonth(year, month);
        for (Map.Entry<StaffArea, Integer> ruleEntry : minimumByArea.entrySet()) {
            StaffArea area = ruleEntry.getKey();
            int minimum = ruleEntry.getValue();
            for (LocalDate date = ym.atDay(1); !date.isAfter(ym.atEndOfMonth()); date = date.plusDays(1)) {
                int working = workingCountByAreaDate.getOrDefault(area.name() + "|" + date, 0);
                if (working < minimum) {
                    warnings.add(new RosterCoverageWarning(area, date.toString(), working, minimum));
                }
            }
        }

        return new RosterMonth(year, month, entryDtos, employeeDtos).coverageWarnings(warnings);
    }

    private Map<String, UserEntity> resolveUsers(List<String> userIds) {
        return userRepository.findAllById(userIds).stream().collect(Collectors.toMap(UserEntity::getId, u -> u));
    }

    private Map<String, ShiftCodeEntity> resolveShiftCodes(List<RosterEntryEntity> entities) {
        List<String> ids = entities.stream().map(RosterEntryEntity::getShiftCodeId).distinct().toList();
        return shiftCodeRepository.findAllById(ids).stream().collect(Collectors.toMap(ShiftCodeEntity::getId, s -> s));
    }

    /**
     * A night shift runs into the next day, so two entries on neighbouring days can want one person in two places.
     * Said, not refused: the manager may be about to change the other one.
     */
    private RosterEntry withOverlapWarning(RosterEntry dto, RosterEntryEntity entry, ShiftCodeEntity code) {
        LocalDate day = entry.getDate();
        List<ShiftTimes.Interval> own = ShiftTimes.on(day, code);
        if (own.isEmpty()) {
            return dto;
        }
        for (RosterEntryEntity near : rosterEntryRepository.findByEmployeeUserIdAndDateBetween(entry.getEmployeeUserId(), day.minusDays(1), day.plusDays(1))) {
            if (near.getId().equals(entry.getId()) || near.getDate().equals(day)) {
                continue;
            }
            List<ShiftTimes.Interval> other = ShiftTimes.on(near.getDate(), codeOf(near));
            if (other.stream().anyMatch(o -> own.stream().anyMatch(i -> i.start().isBefore(o.end()) && o.start().isBefore(i.end())))) {
                return dto.warning("This shift overlaps " + dto.getEmployeeName() + "'s " + codeOf(near).getCode() + " shift of "
                        + DateText.date(near.getDate()) + ". Check the times of both.");
            }
        }
        return dto;
    }

    private RosterEntry toDto(RosterEntryEntity e, UserEntity employee, ShiftCodeEntity shiftCode, String shiftCodeCreatedByEmail) {
        RosterEntry dto = new RosterEntry(
                e.getId(), e.getEmployeeUserId(), employee.getName(), e.getDate().toString(), ShiftCodeService.toDto(shiftCode, shiftCodeCreatedByEmail),
                e.isLocked(), com.sunsetbeach.mapper.TimestampFormat.toUtc(e.getCreatedAt()), com.sunsetbeach.mapper.TimestampFormat.toUtc(e.getUpdatedAt()));
        dto.setEmployeeEmail(employee.getEmail());
        if (e.getNote() != null) {
            dto.note(e.getNote());
        }
        return dto;
    }
}
