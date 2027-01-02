package com.sunsetbeach.service;

import com.sunsetbeach.entity.RosterEntryEntity;
import com.sunsetbeach.entity.RosterImportNameMappingEntity;
import com.sunsetbeach.entity.RosterImportShiftColorMappingEntity;
import com.sunsetbeach.entity.ShiftCodeEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.FillColor;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RosterImportCodeEntry;
import com.sunsetbeach.model.RosterImportCollision;
import com.sunsetbeach.model.RosterImportColorMappingInput;
import com.sunsetbeach.model.RosterImportColorMappingResult;
import com.sunsetbeach.model.RosterImportIssue;
import com.sunsetbeach.model.RosterImportKeptEntry;
import com.sunsetbeach.model.RosterImportNameEntry;
import com.sunsetbeach.model.RosterImportNameMappingInput;
import com.sunsetbeach.model.RosterImportNameMappingResult;
import com.sunsetbeach.model.RosterImportPreview;
import com.sunsetbeach.model.RosterImportResult;
import com.sunsetbeach.model.StaffArea;
import com.sunsetbeach.model.UserCreateInput;
import com.sunsetbeach.repository.RosterEntryRepository;
import com.sunsetbeach.repository.RosterImportNameMappingRepository;
import com.sunsetbeach.repository.RosterImportShiftColorMappingRepository;
import com.sunsetbeach.repository.ShiftCodeRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.rosterimport.ParseIssue;
import com.sunsetbeach.rosterimport.ParsedCell;
import com.sunsetbeach.rosterimport.ParsedPerson;
import com.sunsetbeach.rosterimport.ParsedSchedule;
import com.sunsetbeach.rosterimport.ScheduleParseException;
import com.sunsetbeach.rosterimport.ScheduleWorkbookParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Imports one month of the hotel's hand-built Excel schedule - see {@code
 * ScheduleWorkbookParser}'s own javadoc for what gets read and why. This class is the seam
 * between that pure parsing and actually writing {@code RosterEntry} rows: {@link #preview}
 * parses and resolves but never writes anything, not even a mapping; {@link #createNameMapping}
 * and {@link #createColorMapping} are the only two calls that record a mapping (used repeatedly,
 * as many times as there are unresolved names/colours, independent of any one import); {@link
 * #commit} is the only call that writes {@code RosterEntry} rows, and it re-derives everything
 * fresh from the staged file rather than trusting an earlier preview's word for what's resolved.
 *
 * <p><b>Names are never matched automatically.</b> {@link #resolveName} only ever looks up an
 * exact, previously-confirmed {@code (trimmed, whitespace-collapsed)} spelling - never a fuzzy or
 * cross-month guess. A name with no mapping yet contributes zero {@code RosterEntry} rows and
 * surfaces in {@code RosterImportPreview#names} with {@code mapped: false} until a person resolves
 * it.
 *
 * <p><b>The "9" ambiguity resolves through a remembered mapping, not a hardcoded substitution -
 * and not one scoped by area.</b> Which code text a colour means is the same fact everywhere in
 * this file (confirmed against the hotel's own legend, which lists exactly two "9" entries, not
 * one pair per department, and against how the codes were actually set up) - {@link
 * #createColorMapping} records it once per {@code (rawCode, fillColor)}, full stop. What *is*
 * resolved per area, separately, at read time, is which actual {@code ShiftCode} row that code
 * text points to for a given cell ({@link ShiftCodeService#resolveActive}) - conflating that
 * area-scoped lookup with the colour-to-text mapping itself was an earlier mistake here (see
 * V81__roster_import_color_mapping_global.sql's own comment), not a fact about the file.
 * {@link #createColorMapping} validates, at mapping time - not later, on every future resolution -
 * that the chosen {@code ShiftCode}'s own shape (a single interval or two) actually matches what
 * the colour means, so a wrong pick is refused immediately rather than silently importing the
 * wrong hours.
 *
 * <p><b>Existing entries are never overwritten.</b> A cell whose {@code (employee, date)} already
 * has a {@code RosterEntry} is skipped and reported as a {@link RosterImportCollision}, exactly
 * once, whether during a dry run or a real commit - resolving it, if the imported value should
 * actually win, means clearing or editing that entry by hand first and re-running the import. This
 * also makes {@link #commit} safe to retry after a failure or a lost response: anything already
 * written the first time shows up as a collision the second time, never a duplicate.
 *
 * <p><b>Comments are never read.</b> See {@code ScheduleWorkbookParser}'s own javadoc for why
 * "do not move", specifically, turned out not to have a reliable general mapping onto {@code
 * RosterEntry#locked} in this hotel's own files.
 */
@Service
public class RosterImportService {

    /** How long a staged upload stays resolvable before a stale one is swept - an import is a once-a-month, few-minutes-long admin task, not a long-lived session. */
    private static final Duration STAGING_TTL = Duration.ofHours(1);

    private record StagedImport(byte[] fileBytes, int year, int month, boolean replaceMonth, Instant stagedAt) {
    }

    private final Map<String, StagedImport> stagedImports = new ConcurrentHashMap<>();

    private final ScheduleWorkbookParser parser;
    private final ShiftCodeService shiftCodeService;
    private final ShiftCodeRepository shiftCodeRepository;
    private final RosterEntryRepository rosterEntryRepository;
    private final RosterImportNameMappingRepository nameMappingRepository;
    private final RosterImportShiftColorMappingRepository colorMappingRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final AuditLogService auditLogService;
    private final ShiftChangeRequestService shiftRequestService;

    public RosterImportService(
            ScheduleWorkbookParser parser,
            ShiftCodeService shiftCodeService,
            ShiftCodeRepository shiftCodeRepository,
            RosterEntryRepository rosterEntryRepository,
            RosterImportNameMappingRepository nameMappingRepository,
            RosterImportShiftColorMappingRepository colorMappingRepository,
            UserRepository userRepository,
            UserService userService,
            AuditLogService auditLogService,
            ShiftChangeRequestService shiftRequestService) {
        this.parser = parser;
        this.shiftCodeService = shiftCodeService;
        this.shiftCodeRepository = shiftCodeRepository;
        this.rosterEntryRepository = rosterEntryRepository;
        this.nameMappingRepository = nameMappingRepository;
        this.colorMappingRepository = colorMappingRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.auditLogService = auditLogService;
        this.shiftRequestService = shiftRequestService;
    }

    public RosterImportPreview preview(MultipartFile file, int year, int month) {
        return preview(file, year, month, false);
    }

    @Transactional(readOnly = true)
    public RosterImportPreview preview(MultipartFile file, int year, int month, boolean replaceMonth) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Could not read the uploaded file");
        }

        ParsedSchedule schedule = parseOrBadRequest(bytes, year, month);

        sweepExpiredStagedImports();
        String importId = UUID.randomUUID().toString();
        stagedImports.put(importId, new StagedImport(bytes, year, month, replaceMonth, Instant.now()));

        Resolution resolution = resolve(schedule, HotelDay.requireSensibleMonth(year, month), replaceMonth);
        return toPreview(importId, year, month, resolution);
    }

    @Transactional
    public RosterImportNameMappingResult createNameMapping(RosterImportNameMappingInput input, String actorUserId) {
        boolean hasExisting = input.getEmployeeUserId() != null;
        boolean hasNew = input.getNewEmployeeName() != null && !input.getNewEmployeeName().isBlank();
        if (hasExisting == hasNew) {
            throw new BadRequestException("Exactly one of employeeUserId or newEmployeeName is required");
        }
        String rawName = normalizeName(input.getRawName());

        UserEntity employee;
        if (hasExisting) {
            employee = userRepository.findById(input.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        } else {
            // staffArea here is a fact about the person, set immediately - unlike the rest of an
            // EmployeePattern (weeklyDayOff), which one month of attendance can't
            // reliably establish and so is still never fabricated. See RosterImportNameEntry's own
            // suggestedStaffArea description - this is that same value, sent back by the caller.
            UserCreateInput createInput = new UserCreateInput(input.getNewEmployeeName().trim()).role(Role.WAITER);
            if (input.getStaffArea() != null) {
                createInput.staffArea(input.getStaffArea());
            }
            employee = userRepository.findById(userService.create(createInput).getId()).orElseThrow();
        }

        RosterImportNameMappingEntity mapping =
                nameMappingRepository.findByRawName(rawName).orElseGet(RosterImportNameMappingEntity::new);
        mapping.setRawName(rawName);
        mapping.setEmployeeUserId(employee.getId());
        mapping.setCreatedByUserId(actorUserId);
        nameMappingRepository.saveAndFlush(mapping);

        RosterImportNameMappingResult result = new RosterImportNameMappingResult(rawName, employee.getId(), employee.getName());
        return result;
    }

    @Transactional
    public RosterImportColorMappingResult createColorMapping(RosterImportColorMappingInput input, String actorUserId) {
        ShiftCodeEntity shiftCode =
                shiftCodeRepository.findById(input.getShiftCodeId()).orElseThrow(() -> new NotFoundException("Shift code not found"));
        boolean isSplit = shiftCode.getStartTime2() != null;
        boolean expectSplit = input.getFillColor() == FillColor.BLUE;
        if (isSplit != expectSplit) {
            throw new BadRequestException(
                    "Shift code \"" + shiftCode.getCode() + "\" has a " + (isSplit ? "split" : "single") + " schedule, but "
                            + (expectSplit ? "light blue" : "yellow") + " means a " + (expectSplit ? "split" : "single") + " one - this looks like "
                            + "the wrong code for this colour");
        }

        RosterImportShiftColorMappingEntity mapping = colorMappingRepository
                .findByRawCodeAndFillColor(input.getRawCode(), input.getFillColor())
                .orElseGet(RosterImportShiftColorMappingEntity::new);
        mapping.setRawCode(input.getRawCode());
        mapping.setFillColor(input.getFillColor());
        mapping.setResolvedCode(shiftCode.getCode());
        mapping.setCreatedByUserId(actorUserId);
        colorMappingRepository.saveAndFlush(mapping);

        return new RosterImportColorMappingResult(input.getRawCode(), input.getFillColor(), shiftCode.getCode());
    }

    @Transactional
    public RosterImportResult commit(String importId, String actorUserId) {
        StagedImport staged = stagedImports.get(importId);
        if (staged == null) {
            throw new NotFoundException("This import has expired or was never uploaded - upload the file again");
        }

        ParsedSchedule schedule = parseOrBadRequest(staged.fileBytes(), staged.year(), staged.month());
        Resolution resolution = resolve(schedule, YearMonth.of(staged.year(), staged.month()), staged.replaceMonth());
        if (!resolution.issues.isEmpty() || resolution.hasUnmappedNames() || resolution.hasUnresolvedColors()) {
            throw new BadRequestException(
                    "This file can't be imported yet: " + resolution.issues.size() + " problem(s) in the sheet, " + resolution.unmappedNameCount()
                            + " name(s) not matched to an employee, " + resolution.unresolvedColorCount() + " colour(s) of \"9\" not chosen.");
        }

        // Checked before the first write, so a deactivated employee in the file refuses the whole
        // commit instead of leaving half a month behind (nothing is committed on a 400).
        userRepository
                .findAllById(resolution.resolvedCells.stream().map(ResolvedCell::employeeUserId).distinct().toList())
                .forEach(RosterService::requireActiveEmployee);

        // Replace mode: the waiting requests on the entries about to go expire first, then the entries go - the
        // order an approval locks them in (MedicalLeaveService). Same transaction as the creations below.
        List<String> expiredRequestIds = List.of();
        if (!resolution.removeEntryIds.isEmpty()) {
            expiredRequestIds = shiftRequestService.expireForRemovedEntries(resolution.removeEntryIds, actorUserId);
            // Straight through the repository, not RosterService#deleteEntry: that one audits every entry and tells
            // the employee. An import is bulk set-up and sends nothing (RosterChangeTracker is deliberately not called).
            rosterEntryRepository.deleteAllByIdInBatch(resolution.removeEntryIds);
            rosterEntryRepository.flush();
        }

        int created = 0;
        for (ResolvedCell cell : resolution.creates) {
            RosterEntryEntity entity = new RosterEntryEntity();
            entity.setEmployeeUserId(cell.employeeUserId());
            entity.setDate(cell.parsed().date());
            entity.setShiftCodeId(shiftCodeRepository.versionOn(cell.shiftCode(), cell.parsed().date()).getId());
            entity.setCreatedByUserId(actorUserId);
            rosterEntryRepository.save(entity);
            created++;
        }
        rosterEntryRepository.flush();
        int departmentsFilled = fillMissingStaffAreas(resolution.resolvedCells);

        int skipped = resolution.collisions.size();
        int removed = resolution.removeEntryIds.size();
        YearMonth ym = YearMonth.of(staged.year(), staged.month());
        String departments = departmentsFilled > 0 ? ", department set for " + departmentsFilled + " employee(s) who had none" : "";
        if (staged.replaceMonth()) {
            auditLogService.record(
                    AuditAction.ROSTER_MONTH_IMPORTED, AuditEntityType.ROSTER_ENTRY, null,
                    "Replaced " + DateText.month(ym) + " schedule: " + created + " created, " + removed + " removed, "
                            + resolution.unchanged + " unchanged, " + resolution.kept.size() + " kept (locked or sick leave)"
                            + (resolution.missingDays.isEmpty() ? "" : ", days " + resolution.missingDays.get(0) + "-"
                                    + resolution.missingDays.get(resolution.missingDays.size() - 1) + " not in the sheet and left as they were")
                            + departments);
        } else {
            auditLogService.record(
                    AuditAction.ROSTER_MONTH_IMPORTED, AuditEntityType.ROSTER_ENTRY, null,
                    "Imported " + DateText.month(ym) + " schedule: " + created + " entr" + (created == 1 ? "y" : "ies") + " created, " + skipped
                            + " skipped (already scheduled)" + departments);
        }
        shiftRequestService.announceExpired(expiredRequestIds, actorUserId);

        return new RosterImportResult(staged.year(), staged.month(), created, skipped, removed, resolution.unchanged, resolution.kept.size());
    }

    /**
     * Sets {@code User.staffArea} from the department row a person sits under in the sheet - only
     * where it's empty, and only when the sheet puts them under exactly one department. A name
     * mapped to an existing account ({@link #createNameMapping} with {@code employeeUserId}) never
     * got the department a newly created one does, which left most imported staff with none.
     * Never overwrites: a department someone set by hand is a decision, the sheet is a hint. Not
     * the role - nothing in the sheet says who is a cashier or a manager, so imported accounts stay
     * WAITER until an admin sets it.
     */
    private int fillMissingStaffAreas(List<ResolvedCell> cells) {
        Map<String, java.util.Set<StaffArea>> areasByEmployee = new LinkedHashMap<>();
        for (ResolvedCell cell : cells) {
            if (cell.parsed().staffArea() != null) {
                areasByEmployee.computeIfAbsent(cell.employeeUserId(), k -> new java.util.HashSet<>()).add(cell.parsed().staffArea());
            }
        }
        int filled = 0;
        for (Map.Entry<String, java.util.Set<StaffArea>> e : areasByEmployee.entrySet()) {
            if (e.getValue().size() != 1) {
                continue;
            }
            UserEntity user = userRepository.findById(e.getKey()).orElse(null);
            if (user != null && user.getStaffArea() == null) {
                user.setStaffArea(e.getValue().iterator().next());
                userRepository.save(user);
                filled++;
            }
        }
        userRepository.flush();
        return filled;
    }

    private ParsedSchedule parseOrBadRequest(byte[] bytes, int year, int month) {
        try {
            return parser.parse(new ByteArrayInputStream(bytes), year, month);
        } catch (ScheduleParseException e) {
            throw new BadRequestException(e.getMessage());
        }
    }

    private void sweepExpiredStagedImports() {
        Instant cutoff = Instant.now().minus(STAGING_TTL);
        stagedImports.entrySet().removeIf(e -> e.getValue().stagedAt().isBefore(cutoff));
    }

    // --- Shared resolution, used by both preview() and commit() ---

    private record ResolvedCell(ParsedCell parsed, String employeeUserId, ShiftCodeEntity shiftCode) {
    }

    private final class Resolution {
        final List<ParseIssue> issues = new ArrayList<>();
        final List<ResolvedCell> resolvedCells = new ArrayList<>();
        final Map<String, NameStatus> namesByRawName = new LinkedHashMap<>();
        final Map<String, CodeStatus> codesByKey = new LinkedHashMap<>();
        final List<RosterImportCollision> collisions = new ArrayList<>();
        List<Integer> missingDays = List.of();
        java.util.Set<String> existingEntryDates = java.util.Set.of();
        boolean replace;
        /** Replace mode: every mapped person the file has a row for, with codes or without. */
        final java.util.Set<String> fileEmployeeIds = new java.util.LinkedHashSet<>();
        /** The cells that become a new entry: free days, plus (replace mode) the days whose entry is replaced. */
        final List<ResolvedCell> creates = new ArrayList<>();
        /** Replace mode: the entries deleted. */
        final List<String> removeEntryIds = new ArrayList<>();
        /** Replace mode: days that already match the file. */
        int unchanged;
        final List<RosterImportKeptEntry> kept = new ArrayList<>();

        boolean hasUnmappedNames() {
            return namesByRawName.values().stream().anyMatch(n -> !n.mapped);
        }

        long unmappedNameCount() {
            return namesByRawName.values().stream().filter(n -> !n.mapped).count();
        }

        boolean hasUnresolvedColors() {
            return codesByKey.values().stream().anyMatch(c -> c.fillColor != null && !c.resolved);
        }

        long unresolvedColorCount() {
            return codesByKey.values().stream().filter(c -> c.fillColor != null && !c.resolved).count();
        }
    }

    private static final class NameStatus {
        long occurrences;
        boolean mapped;
        String employeeUserId;
        String employeeName;
        StaffArea suggestedStaffArea;
    }

    private static final class CodeStatus {
        String rawCode;
        FillColor fillColor;
        long occurrences;
        boolean resolved;
        String shiftCodeDescription;
    }

    private Resolution resolve(ParsedSchedule schedule, YearMonth ym, boolean replace) {
        Resolution resolution = new Resolution();
        resolution.replace = replace;
        resolution.issues.addAll(schedule.issues());
        resolution.missingDays = schedule.missingDays();
        List<ParseIssue> unknownCodes = new ArrayList<>();

        Map<String, Optional<UserEntity>> nameLookupCache = new java.util.HashMap<>();
        Map<String, Optional<ShiftCodeEntity>> shiftCodeLookupCache = new java.util.HashMap<>();
        Map<String, Optional<RosterImportShiftColorMappingEntity>> colorLookupCache = new java.util.HashMap<>();

        // Replace mode: a person whose row is empty all month is still in the file, and what the file says
        // about them is "no shifts". They must be mapped like any name - without it the import cannot know
        // whose shifts to remove. The ordinary mode has nothing to create for them and ignores the row.
        if (replace) {
            for (ParsedPerson person : schedule.people()) {
                NameStatus nameStatus = resolution.namesByRawName.computeIfAbsent(person.rawName(), n -> new NameStatus());
                if (nameStatus.suggestedStaffArea == null) {
                    nameStatus.suggestedStaffArea = person.staffArea();
                }
                if (nameStatus.employeeUserId == null) {
                    UserEntity employee = nameLookupCache
                            .computeIfAbsent(person.rawName(), n -> nameMappingRepository.findByRawName(n).flatMap(m -> userRepository.findById(m.getEmployeeUserId())))
                            .orElse(null);
                    if (employee != null) {
                        nameStatus.mapped = true;
                        nameStatus.employeeUserId = employee.getId();
                        nameStatus.employeeName = employee.getName();
                    }
                }
            }
        }

        for (ParsedCell cell : schedule.cells()) {
            NameStatus nameStatus =
                    resolution.namesByRawName.computeIfAbsent(cell.rawName(), n -> new NameStatus());
            nameStatus.occurrences++;
            if (nameStatus.suggestedStaffArea == null) {
                nameStatus.suggestedStaffArea = cell.staffArea();
            }
            if (nameStatus.employeeUserId == null) {
                UserEntity employee = nameLookupCache
                        .computeIfAbsent(cell.rawName(), n -> nameMappingRepository.findByRawName(n).flatMap(m -> userRepository.findById(m.getEmployeeUserId())))
                        .orElse(null);
                if (employee != null) {
                    nameStatus.mapped = true;
                    nameStatus.employeeUserId = employee.getId();
                    nameStatus.employeeName = employee.getName();
                }
            }

            // Grouped by text alone (plus colour for "9") - never by area. Which code text a
            // colour means is the same fact everywhere in the file; see this class's own javadoc
            // for why area belongs to the separate ShiftCode lookup below, not to this key.
            String codeKey = cell.rawCode() + "|" + cell.fillColor();
            CodeStatus codeStatus = resolution.codesByKey.computeIfAbsent(codeKey, k -> {
                CodeStatus s = new CodeStatus();
                s.rawCode = cell.rawCode();
                s.fillColor = cell.fillColor();
                return s;
            });
            codeStatus.occurrences++;

            String effectiveCode;
            if (cell.fillColor() != null) {
                String colorCacheKey = cell.rawCode() + "|" + cell.fillColor();
                RosterImportShiftColorMappingEntity mapping = colorLookupCache
                        .computeIfAbsent(colorCacheKey, k -> colorMappingRepository.findByRawCodeAndFillColor(cell.rawCode(), cell.fillColor()))
                        .orElse(null);
                if (mapping == null) {
                    continue; // awaiting POST /roster/import/color-mappings - not an issue, see this class's own javadoc
                }
                effectiveCode = mapping.getResolvedCode();
            } else {
                effectiveCode = cell.rawCode();
            }

            String shiftCacheKey = cell.staffArea() + "|" + effectiveCode;
            String effectiveCodeFinal = effectiveCode;
            ShiftCodeEntity shiftCode = shiftCodeLookupCache
                    .computeIfAbsent(shiftCacheKey, k -> shiftCodeService.resolveActive(cell.staffArea(), effectiveCodeFinal))
                    .orElse(null);
            if (shiftCode == null) {
                unknownCodes.add(new ParseIssue(
                        cell.cellRef(), "Unknown code \"" + effectiveCode + "\" for " + StaffAreas.label(cell.staffArea())
                                + ": add it (or bring it back) on the Shift codes page"));
                continue;
            }
            if (!codeStatus.resolved) {
                codeStatus.resolved = true;
                codeStatus.shiftCodeDescription = describeHours(shiftCode);
            }

            if (nameStatus.employeeUserId != null) {
                resolution.resolvedCells.add(new ResolvedCell(cell, nameStatus.employeeUserId, shiftCode));
            }
        }

        resolution.issues.addAll(ScheduleWorkbookParser.oneLinePerCause(unknownCodes));

        if (replace) {
            resolution.namesByRawName.values().stream().filter(n -> n.employeeUserId != null).forEach(n -> resolution.fileEmployeeIds.add(n.employeeUserId));
        }

        // Existing entries: batched over the whole month, not one query per cell.
        if (replace || !resolution.resolvedCells.isEmpty()) {
            List<RosterEntryEntity> existing = rosterEntryRepository.findByDateBetween(ym.atDay(1), ym.atEndOfMonth());
            Map<String, RosterEntryEntity> existingByKey =
                    existing.stream().collect(Collectors.toMap(e -> e.getEmployeeUserId() + "|" + e.getDate(), e -> e, (a, b) -> a));
            resolution.existingEntryDates = existingByKey.keySet();

            Map<String, ShiftCodeEntity> existingShiftCodes = shiftCodeRepository
                    .findAllById(existing.stream().map(RosterEntryEntity::getShiftCodeId).distinct().toList()).stream()
                    .collect(Collectors.toMap(ShiftCodeEntity::getId, s -> s));
            java.util.Set<String> employeeIds = new java.util.LinkedHashSet<>(resolution.fileEmployeeIds);
            resolution.resolvedCells.forEach(c -> employeeIds.add(c.employeeUserId()));
            Map<String, UserEntity> employeesById = userRepository
                    .findAllById(employeeIds).stream()
                    .collect(Collectors.toMap(UserEntity::getId, u -> u));

            if (!replace) {
                for (ResolvedCell cell : resolution.resolvedCells) {
                    String key = cell.employeeUserId() + "|" + cell.parsed().date();
                    RosterEntryEntity existingEntry = existingByKey.get(key);
                    if (existingEntry == null) {
                        resolution.creates.add(cell);
                        continue;
                    }
                    UserEntity employee = employeesById.get(cell.employeeUserId());
                    ShiftCodeEntity existingShiftCode = existingShiftCodes.get(existingEntry.getShiftCodeId());
                    resolution.collisions.add(new RosterImportCollision(
                            employee.getName(), cell.parsed().date().toString(),
                            existingShiftCode != null ? describeHours(existingShiftCode) : "(unknown)", describeHours(cell.shiftCode())));
                }
            } else {
                resolveReplacement(resolution, existing, existingShiftCodes, employeesById);
            }
        }

        return resolution;
    }

    /**
     * "Replace this month": a difference against the file for the people it names and the days of the month. The one
     * function behind the preview's numbers and the commit's writes. A locked entry and a sick-leave entry (a code that
     * needs a certificate, with or without one on file) are never touched; they are listed when the file says something
     * else for that day. People the file does not name are not looked at at all.
     */
    private void resolveReplacement(
            Resolution resolution, List<RosterEntryEntity> existing, Map<String, ShiftCodeEntity> existingShiftCodes,
            Map<String, UserEntity> employeesById) {
        Map<String, ResolvedCell> cellByKey = new LinkedHashMap<>();
        for (ResolvedCell cell : resolution.resolvedCells) {
            cellByKey.putIfAbsent(cell.employeeUserId() + "|" + cell.parsed().date(), cell);
        }
        java.util.Set<String> withCodes = new java.util.HashSet<>();
        resolution.resolvedCells.forEach(c -> withCodes.add(c.employeeUserId()));
        java.util.Set<String> keysSeen = new java.util.HashSet<>();
        for (RosterEntryEntity entry : existing) {
            if (!employeesById.containsKey(entry.getEmployeeUserId())) {
                continue; // not in the file
            }
            if (resolution.missingDays.contains(entry.getDate().getDayOfMonth())) {
                continue; // the sheet has no column for that day: nothing said, nothing removed
            }
            UserEntity owner = employeesById.get(entry.getEmployeeUserId());
            if (!owner.isActive() && !withCodes.contains(owner.getId())) {
                // Nothing to write for them, and a deactivated employee keeps their entries: listed, never removed.
                // (One with codes in the file still refuses the commit, as before.)
                ShiftCodeEntity kept = existingShiftCodes.get(entry.getShiftCodeId());
                resolution.kept.add(new RosterImportKeptEntry(
                        owner.getName(), entry.getDate().toString(), kept != null ? kept.getCode() : "?",
                        kept != null ? describeHours(kept) : "(unknown)", RosterImportKeptEntry.ReasonEnum.INACTIVE));
                continue;
            }
            String key = entry.getEmployeeUserId() + "|" + entry.getDate();
            keysSeen.add(key);
            ResolvedCell cell = cellByKey.get(key);
            ShiftCodeEntity current = existingShiftCodes.get(entry.getShiftCodeId());
            if (cell != null && current != null && sameShift(current, cell.shiftCode())) {
                resolution.unchanged++;
                continue;
            }
            boolean sickLeave = current != null && current.isRequiresCertificate();
            if (entry.isLocked() || sickLeave) {
                // Explicit here on purpose: nothing else in this import protects them.
                resolution.kept.add(new RosterImportKeptEntry(
                        employeesById.get(entry.getEmployeeUserId()).getName(), entry.getDate().toString(),
                        current != null ? current.getCode() : "?", current != null ? describeHours(current) : "(unknown)",
                        entry.isLocked() ? RosterImportKeptEntry.ReasonEnum.LOCKED : RosterImportKeptEntry.ReasonEnum.SICK_LEAVE));
                continue;
            }
            resolution.removeEntryIds.add(entry.getId());
            if (cell != null) {
                resolution.creates.add(cell);
            }
        }
        for (Map.Entry<String, ResolvedCell> e : cellByKey.entrySet()) {
            if (!keysSeen.contains(e.getKey())) {
                resolution.creates.add(e.getValue());
            }
        }
    }

    /** The same code of the same department: the entry already is what the file says, whichever version row carries it. */
    private static boolean sameShift(ShiftCodeEntity a, ShiftCodeEntity b) {
        return Objects.equals(a.getCode(), b.getCode()) && Objects.equals(a.getStaffArea(), b.getStaffArea());
    }

    private RosterImportPreview toPreview(String importId, int year, int month, Resolution resolution) {
        List<RosterImportNameEntry> names = resolution.namesByRawName.entrySet().stream()
                .map(e -> {
                    NameStatus s = e.getValue();
                    RosterImportNameEntry dto = new RosterImportNameEntry(e.getKey(), (int) s.occurrences, s.mapped);
                    if (s.employeeUserId != null) {
                        dto.setEmployeeUserId(org.openapitools.jackson.nullable.JsonNullable.of(s.employeeUserId));
                        dto.setEmployeeName(org.openapitools.jackson.nullable.JsonNullable.of(s.employeeName));
                    }
                    if (s.suggestedStaffArea != null) {
                        dto.setSuggestedStaffArea(org.openapitools.jackson.nullable.JsonNullable.of(s.suggestedStaffArea));
                    }
                    return dto;
                })
                .toList();

        List<RosterImportCodeEntry> codes = resolution.codesByKey.values().stream()
                .map(s -> {
                    RosterImportCodeEntry dto = new RosterImportCodeEntry(s.rawCode, (int) s.occurrences, s.resolved);
                    if (s.fillColor != null) {
                        dto.setFillColor(org.openapitools.jackson.nullable.JsonNullable.of(s.fillColor));
                    }
                    if (s.shiftCodeDescription != null) {
                        dto.setShiftCodeDescription(org.openapitools.jackson.nullable.JsonNullable.of(s.shiftCodeDescription));
                    }
                    return dto;
                })
                .toList();

        long entriesToCreate = resolution.creates.size();

        boolean canCommit = resolution.issues.isEmpty() && !resolution.hasUnmappedNames() && !resolution.hasUnresolvedColors();

        return new RosterImportPreview(
                importId, year, month, names, codes, resolution.issues.stream().map(i -> {
                    RosterImportIssue dto = new RosterImportIssue(i.message());
                    if (i.cellRef() != null) {
                        dto.setCellRef(org.openapitools.jackson.nullable.JsonNullable.of(i.cellRef()));
                    }
                    return dto;
                }).toList(),
                resolution.collisions, (int) entriesToCreate, canCommit,
                resolution.replace, resolution.removeEntryIds.size(), resolution.unchanged, resolution.kept, resolution.missingDays);
    }

    private static String normalizeName(String text) {
        return text.trim().replaceAll("\\s+", " ");
    }

    /** Informal, human-facing only - not used for any resolution logic. */
    private static String describeHours(ShiftCodeEntity shiftCode) {
        String hours = ShiftLabels.hours(shiftCode);
        return Character.toUpperCase(hours.charAt(0)) + hours.substring(1);
    }
}
