package com.sunsetbeach.service;

import com.sunsetbeach.entity.EmployeePatternEntity;
import com.sunsetbeach.entity.RosterEntryEntity;
import com.sunsetbeach.entity.RosterImportShiftColorMappingEntity;
import com.sunsetbeach.entity.ShiftCodeEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.ForbiddenException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.FillColor;
import com.sunsetbeach.model.ShiftCode;
import com.sunsetbeach.model.ShiftCodeCreateInput;
import com.sunsetbeach.model.ShiftCodeKind;
import com.sunsetbeach.model.ShiftCodeVersionInput;
import com.sunsetbeach.model.StaffArea;
import com.sunsetbeach.repository.EmployeePatternRepository;
import com.sunsetbeach.repository.RosterEntryRepository;
import com.sunsetbeach.repository.RosterImportShiftColorMappingRepository;
import com.sunsetbeach.repository.ShiftCodeRepository;
import com.sunsetbeach.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shift codes are data, not an enum - each one carries its own optional area, its own
 * interval(s), and whether it counts as worked and/or is paid, matching how the source
 * spreadsheet's legend behaves (a code's own hours drifting between one month's legend and the
 * next, and - the "9" case - the same code letter occasionally covering two genuinely different
 * shifts, told apart on paper by cell fill colour rather than by department; see
 * {@code ShiftCode}'s own openapi.yaml description). See V57__staff_area_and_shift_code.sql for
 * why a row here is never updated once any {@code RosterEntry} references it - "editing" hours is
 * {@link #createVersion}, which retires the previous version for new use without touching what
 * already happened under it. {@link #create} only ever defines a code that isn't there yet, and
 * {@link #updateActive} takes a code out of use (or back into it) without touching its history.
 */
@Service
public class ShiftCodeService {

    // Representative swatches, not the literal Excel value: YELLOW is exact (this workbook's own
    // pure-ARGB "Yellow", FFFFFF00 - see ScheduleWorkbookParser's own YELLOW_ARGB constant), but
    // BLUE is a theme colour ("Accent 4, Lighter 80%") whose actual RGB depends on the workbook's
    // own theme1.xml, which is never persisted anywhere - only this coarse YELLOW/BLUE
    // classification is (RosterImportShiftColorMapping.fillColor). Good enough for a suggestion
    // the admin can freely override (see computeSuggestedColorHex) - not a claim of exactness.
    private static final Map<FillColor, String> FILL_COLOR_HEX = Map.of(FillColor.YELLOW, "#FFFF00", FillColor.BLUE, "#ADD8E6");

    private final TransactionLock transactionLock;
    private final ShiftCodeRepository shiftCodeRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final RosterImportShiftColorMappingRepository colorMappingRepository;
    private final RosterEntryRepository rosterEntryRepository;
    private final EmployeePatternRepository employeePatternRepository;
    private final Clock clock;

    public ShiftCodeService(
            ShiftCodeRepository shiftCodeRepository,
            UserRepository userRepository,
            AuditLogService auditLogService,
            RosterImportShiftColorMappingRepository colorMappingRepository,
            RosterEntryRepository rosterEntryRepository,
            EmployeePatternRepository employeePatternRepository,
            Clock clock,
            TransactionLock transactionLock) {
        this.transactionLock = transactionLock;
        this.shiftCodeRepository = shiftCodeRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.colorMappingRepository = colorMappingRepository;
        this.rosterEntryRepository = rosterEntryRepository;
        this.employeePatternRepository = employeePatternRepository;
        this.clock = clock;
    }

    /**
     * With {@code staffArea} given, this is a *resolved* view for that one area - every
     * area-scoped code for it, plus every shared code whose {@code code} string isn't also
     * defined for this area (the area-scoped version wins and the shared one is left out, never
     * both - see {@code ShiftCode}'s own openapi.yaml description). Without {@code staffArea},
     * every active row is returned exactly as stored, area-scoped and shared alike, for the
     * shift-code management screen itself, where seeing both rows of a collision is the point.
     */
    @Transactional(readOnly = true)
    public List<ShiftCode> list(StaffArea staffArea) {
        return list(staffArea, false);
    }

    /** {@code includeRetired} adds the codes that can be brought back: the latest version of each one with no active version. */
    @Transactional(readOnly = true)
    public List<ShiftCode> list(StaffArea staffArea, boolean includeRetired) {
        List<ShiftCodeEntity> entities =
                new java.util.ArrayList<>(staffArea != null ? resolveForArea(staffArea) : shiftCodeRepository.findByActiveTrue());
        if (includeRetired) {
            shiftCodeRepository.findAll().stream()
                    .filter(c -> staffArea == null || c.getStaffArea() == staffArea)
                    .collect(Collectors.groupingBy(c -> c.getStaffArea() + "|" + c.getCode()))
                    .values().stream()
                    .filter(versions -> versions.stream().noneMatch(ShiftCodeEntity::isActive))
                    .map(versions -> versions.stream().max(Comparator.comparing(ShiftCodeEntity::getEffectiveFrom)).orElseThrow())
                    .sorted(Comparator.comparing(ShiftCodeEntity::getCode))
                    .forEach(entities::add);
        }
        Map<String, String> emailsById = resolveCreatorEmails(entities);
        return entities.stream().map(e -> toDtoForApi(e, emailsById.get(e.getCreatedByUserId()))).toList();
    }

    private List<ShiftCodeEntity> resolveForArea(StaffArea staffArea) {
        List<ShiftCodeEntity> areaScoped = shiftCodeRepository.findByStaffAreaAndActiveTrue(staffArea);
        List<ShiftCodeEntity> shared = shiftCodeRepository.findByStaffAreaIsNullAndActiveTrue();
        Set<String> areaScopedCodes = areaScoped.stream().map(ShiftCodeEntity::getCode).collect(Collectors.toSet());
        return java.util.stream.Stream.concat(areaScoped.stream(), shared.stream().filter(s -> !areaScopedCodes.contains(s.getCode()))).toList();
    }

    /**
     * The single-code version of {@link #resolveForArea}'s own precedence (area-scoped wins over
     * shared) - what {@code RosterImportService} resolves every code (including a "9" already
     * substituted via its own colour mapping) against, the same way any other write path would. The exact text first; only when nothing has
     * it, the text ignoring letter case ("mc" typed for MC) - and only if exactly one code fits.
     */
    java.util.Optional<ShiftCodeEntity> resolveActive(StaffArea staffArea, String code) {
        return shiftCodeRepository.findByStaffAreaAndCodeAndActiveTrue(staffArea, code)
                .or(() -> shiftCodeRepository.findByStaffAreaAndCodeAndActiveTrue(null, code))
                .or(() -> {
                    List<ShiftCodeEntity> inArea = staffArea == null ? List.of() : ignoringCase(shiftCodeRepository.findByStaffAreaAndActiveTrue(staffArea), code);
                    List<ShiftCodeEntity> found = !inArea.isEmpty() ? inArea : ignoringCase(shiftCodeRepository.findByStaffAreaIsNullAndActiveTrue(), code);
                    return found.size() == 1 ? java.util.Optional.of(found.get(0)) : java.util.Optional.empty();
                });
    }

    private static List<ShiftCodeEntity> ignoringCase(List<ShiftCodeEntity> codes, String code) {
        return codes.stream().filter(c -> c.getCode().equalsIgnoreCase(code)).toList();
    }

    @Transactional
    public ShiftCode create(ShiftCodeCreateInput input, String actorUserId) {
        return create(input, actorUserId, true);
    }

    /**
     * {@code POST /shift-codes} - a code this area doesn't have yet, whatever its letter case. One that exists is
     * changed with Edit ({@link #createVersion}) or brought back ({@link #updateActive}): "New" used to replace its
     * hours without a word.
     */
    @Transactional
    public ShiftCode create(ShiftCodeCreateInput input, String actorUserId, boolean mayChangeCertificate) {
        transactionLock.hold("shift-code");
        List<ShiftCodeEntity> same = shiftCodeRepository.findAll().stream()
                .filter(c -> c.getStaffArea() == input.getStaffArea() && c.getCode().equalsIgnoreCase(input.getCode()))
                .toList();
        same.stream().filter(ShiftCodeEntity::isActive).findFirst().ifPresent(c -> {
            throw new ConflictException(c.getCode() + " already exists (" + ShiftLabels.hours(c) + "). Change it with Edit.");
        });
        same.stream().max(Comparator.comparing(ShiftCodeEntity::getEffectiveFrom)).ifPresent(c -> {
            throw new ConflictException(c.getCode() + " already exists (" + ShiftLabels.hours(c)
                    + ") but is retired. Bring it back from the Retired list, then change it with Edit.");
        });
        return createOrReplace(input, actorUserId, mayChangeCertificate);
    }

    /**
     * {@link #create} for a caller that has already decided to redefine a code it knows exists ({@code
     * RosterGridImportService}, an administrator's answer about a code in the file): the current version, if any,
     * is retired and this one takes over.
     */
    @Transactional
    ShiftCode createOrReplace(ShiftCodeCreateInput input, String actorUserId, boolean mayChangeCertificate) {
        LocalTime start1 = parseTime(input.getStartTime1().orElse(null));
        LocalTime end1 = parseTime(input.getEndTime1().orElse(null));
        LocalTime start2 = parseTime(input.getStartTime2().orElse(null));
        LocalTime end2 = parseTime(input.getEndTime2().orElse(null));
        validateIntervals(start1, end1, start2, end2);
        validateKindShape(input.getKind(), start1, start2, input.getCountsAsWorked());

        // One version per start date (V57's unique index): say so, with the way out, instead of
        // letting the insert hit the index and surface as a generic 500.
        LocalDate effectiveFrom = LocalDate.parse(input.getEffectiveFrom());
        if (shiftCodeRepository.findByStaffAreaAndCode(input.getStaffArea(), input.getCode()).stream()
                .anyMatch(v -> v.getEffectiveFrom().equals(effectiveFrom))) {
            throw new ConflictException("\"" + input.getCode() + "\" already has a version starting " + DateText.date(effectiveFrom)
                    + " - edit that code instead (a new version, or the same start date to replace it), or pick a different date");
        }

        // Omitted, the certificate flag is the previous version's: redefining MC's terms must not
        // quietly stop asking for certificates.
        List<ShiftCodeEntity> versions = shiftCodeRepository.findByStaffAreaAndCode(input.getStaffArea(), input.getCode());
        boolean previouslyRequired = versions.stream()
                .max(Comparator.comparing(ShiftCodeEntity::isActive).thenComparing(ShiftCodeEntity::getEffectiveFrom))
                .map(ShiftCodeEntity::isRequiresCertificate)
                .orElse(false);
        boolean requiresCertificate = requiresCertificate(input.getRequiresCertificate(), input.getKind(), previouslyRequired);
        requireMayChangeCertificateFlag(mayChangeCertificate, previouslyRequired, requiresCertificate);

        // Retires the current version of this exact (staffArea, code) pair, if one exists - the
        // new row takes over for anything created from here on, every RosterEntry already
        // pointing at the old one keeps meaning what it meant.
        shiftCodeRepository.findByStaffAreaAndCodeAndActiveTrue(input.getStaffArea(), input.getCode()).ifPresent(existing -> {
            existing.setActive(false);
            shiftCodeRepository.save(existing);
        });

        ShiftCodeEntity entity = new ShiftCodeEntity();
        entity.setStaffArea(input.getStaffArea());
        entity.setCode(input.getCode());
        entity.setKind(input.getKind());
        entity.setStartTime1(start1);
        entity.setEndTime1(end1);
        entity.setStartTime2(start2);
        entity.setEndTime2(end2);
        entity.setCountsAsWorked(input.getCountsAsWorked());
        entity.setPaid(input.getIsPaid());
        entity.setEffectiveFrom(effectiveFrom);
        entity.setRequiresCertificate(requiresCertificate);
        entity.setCreatedByUserId(actorUserId);

        ShiftCodeEntity saved = shiftCodeRepository.saveAndFlush(entity);

        String creatorEmail = userRepository.findById(actorUserId).map(UserEntity::getEmail).orElse(null);
        String areaDescription = saved.getStaffArea() != null ? saved.getStaffArea().getValue() : "shared (every area)";
        auditLogService.record(
                AuditAction.SHIFT_CODE_CREATED,
                AuditEntityType.SHIFT_CODE,
                saved.getId(),
                "Defined " + areaDescription + " code \"" + saved.getCode() + "\" as " + saved.getKind().getValue()
                        + ", effective " + DateText.date(saved.getEffectiveFrom()));

        return toDtoForApi(saved, creatorEmail);
    }

    /**
     * {@code POST /shift-codes/{id}/versions} - the shift-code screen's edit action. Same
     * versioning as {@link #create} (the current row is retired, a new one takes over, nothing is
     * edited in place), with {@code effectiveFrom} taken from the input - today on the shared
     * {@link Clock} when omitted - and one addition {@code create} doesn't have: entries dated
     * from {@code effectiveFrom} on, and employee patterns, that point at any version of this
     * {@code (staffArea, code)} move to the new version. Earlier entries keep theirs, so days
     * before the effective date still read the terms they were planned under. Entries are
     * re-pointed through the entity (not a bulk UPDATE) so their own {@code updatedAt} moves - the
     * grid re-import's staleness check reads it.
     *
     * <p>The date may be in the past or the future, with three limits:
     * <ul>
     *   <li>Not before the code's first version - nothing governs days before it (400).
     *   <li>Not before the current version's own start (409). Landing inside an older version's
     *       range would mean inserting into, or deleting from, the middle of the history; this
     *       method only ever extends its end.
     *   <li>Equal to the current version's start: that version is amended in place (one version
     *       per start date, V57's unique index), so the same day's second edit, or a correction
     *       of a version that started earlier, doesn't leave two rows with one date. Entries
     *       from that date on read the new terms - a past date rewrites those days, which is
     *       what the caller asked for. Safe only while no entry dated <em>before</em> the date
     *       points at the version, since that one would be reinterpreted without being covered
     *       by the new date (409).
     * </ul>
     *
     * <p>A future date leaves days before it on the current version, but the new row is already
     * the code's current (active) one, so the shift-code list and a pattern's default code show
     * it from now on.
     */
    @Transactional
    public ShiftCode createVersion(String id, ShiftCodeVersionInput input, String actorUserId) {
        return createVersion(id, input, actorUserId, true);
    }

    @Transactional
    public ShiftCode createVersion(String id, ShiftCodeVersionInput input, String actorUserId, boolean mayChangeCertificate) {
        ShiftCodeEntity current = shiftCodeRepository.findById(id).orElseThrow(() -> new NotFoundException("Shift code not found"));
        if (!current.isActive()) {
            throw new ConflictException("This is a retired version of \"" + current.getCode() + "\" - edit the current one instead");
        }
        LocalTime start1 = parseTime(input.getStartTime1().orElse(null));
        LocalTime end1 = parseTime(input.getEndTime1().orElse(null));
        LocalTime start2 = parseTime(input.getStartTime2().orElse(null));
        LocalTime end2 = parseTime(input.getEndTime2().orElse(null));
        validateIntervals(start1, end1, start2, end2);
        validateKindShape(input.getKind(), start1, start2, input.getCountsAsWorked());

        LocalDate today = LocalDate.now(clock);
        LocalDate effectiveFrom = parseEffectiveFrom(input.getEffectiveFrom(), today);
        LocalDate firstStart = shiftCodeRepository.findByStaffAreaAndCode(current.getStaffArea(), current.getCode()).stream()
                .map(ShiftCodeEntity::getEffectiveFrom)
                .min(Comparator.naturalOrder())
                .orElse(current.getEffectiveFrom());
        if (effectiveFrom.isBefore(firstStart)) {
            throw new BadRequestException("\"" + current.getCode() + "\" was first defined effective " + DateText.date(firstStart) + " - a new version can't start before that");
        }
        if (effectiveFrom.isBefore(current.getEffectiveFrom())) {
            throw new ConflictException("\"" + current.getCode() + "\" already has a version starting " + DateText.date(current.getEffectiveFrom())
                    + " - a new version can start on that date (replacing it) or later, not before it");
        }
        String before = describeTerms(current);
        boolean requiresCertificate = requiresCertificate(input.getRequiresCertificate(), input.getKind(), current.isRequiresCertificate());
        requireMayChangeCertificateFlag(mayChangeCertificate, current.isRequiresCertificate(), requiresCertificate);

        ShiftCodeEntity target;
        if (current.getEffectiveFrom().isBefore(effectiveFrom)) {
            current.setActive(false);
            shiftCodeRepository.save(current);
            target = new ShiftCodeEntity();
            target.setStaffArea(current.getStaffArea());
            target.setCode(current.getCode());
            target.setEffectiveFrom(effectiveFrom);
            target.setCreatedByUserId(actorUserId);
        } else {
            if (rosterEntryRepository.existsByShiftCodeIdAndDateBefore(current.getId(), effectiveFrom)) {
                throw new ConflictException("\"" + current.getCode() + "\" version from " + DateText.date(effectiveFrom)
                        + " is already used on earlier days - replacing it would change them too");
            }
            target = current;
        }
        target.setKind(input.getKind());
        target.setStartTime1(start1);
        target.setEndTime1(end1);
        target.setStartTime2(start2);
        target.setEndTime2(end2);
        target.setCountsAsWorked(input.getCountsAsWorked());
        target.setPaid(input.getIsPaid());
        target.setDisplayColor(input.getDisplayColor().orElse(null));
        target.setRequiresCertificate(requiresCertificate);
        ShiftCodeEntity saved = shiftCodeRepository.saveAndFlush(target);

        List<String> otherVersionIds = shiftCodeRepository.findByStaffAreaAndCode(saved.getStaffArea(), saved.getCode()).stream()
                .map(ShiftCodeEntity::getId)
                .filter(versionId -> !versionId.equals(saved.getId()))
                .toList();
        int movedEntries = 0;
        int movedPatterns = 0;
        if (!otherVersionIds.isEmpty()) {
            List<RosterEntryEntity> entries = rosterEntryRepository.findByShiftCodeIdInAndDateGreaterThanEqual(otherVersionIds, effectiveFrom);
            entries.forEach(e -> e.setShiftCodeId(saved.getId()));
            rosterEntryRepository.saveAllAndFlush(entries);
            movedEntries = entries.size();
            List<EmployeePatternEntity> patterns = employeePatternRepository.findByDefaultShiftCodeIdIn(otherVersionIds);
            patterns.forEach(pattern -> pattern.setDefaultShiftCodeId(saved.getId()));
            employeePatternRepository.saveAllAndFlush(patterns);
            movedPatterns = patterns.size();
        }

        auditLogService.record(
                AuditAction.SHIFT_CODE_VERSIONED,
                AuditEntityType.SHIFT_CODE,
                saved.getId(),
                "Changed code \"" + saved.getCode() + "\" from " + DateText.date(effectiveFrom) + (effectiveFrom.isBefore(today) ? " (a past date - days from then on were recalculated)" : "")
                        + ": " + before + " -> " + describeTerms(saved)
                        + "; moved " + movedEntries + " roster entries (" + DateText.date(effectiveFrom) + " on) and " + movedPatterns + " employee patterns to it");

        String creatorEmail = userRepository.findById(saved.getCreatedByUserId()).map(UserEntity::getEmail).orElse(null);
        return toDtoForApi(saved, creatorEmail);
    }

    private static LocalDate parseEffectiveFrom(String value, LocalDate today) {
        if (value == null) return today;
        try {
            return LocalDate.parse(value);
        } catch (java.time.format.DateTimeParseException e) {
            throw new BadRequestException("The start date must be a date like 2026-10-03");
        }
    }

    private static String describeTerms(ShiftCodeEntity e) {
        String hours = e.getStartTime1() == null ? "no fixed hours"
                : e.getStartTime1() + "-" + e.getEndTime1() + (e.getStartTime2() != null ? ", " + e.getStartTime2() + "-" + e.getEndTime2() : "");
        return (e.getKind() != null ? e.getKind().getValue() : "kind unset") + ", " + hours
                + ", " + (e.isCountsAsWorked() ? "worked" : "not worked") + ", " + (e.isPaid() ? "paid" : "unpaid")
                + (e.isRequiresCertificate() ? ", needs a medical certificate" : "");
    }

    /** The flag a new or edited version gets: what was asked, else what it had - and only ever on an ABSENCE code. */
    private static boolean requiresCertificate(Boolean asked, ShiftCodeKind kind, boolean before) {
        if (asked == null) {
            return before && kind == ShiftCodeKind.ABSENCE;
        }
        if (asked) {
            requireAbsence(kind);
        }
        return asked;
    }

    /**
     * Whether a code needs a medical certificate is ADMIN's to say - a setting of the codes, not work with sick
     * leave. A manager's new version that dropped it would turn sick leave into an ordinary code they could assign.
     */
    private static void requireMayChangeCertificateFlag(boolean mayChange, boolean before, boolean after) {
        if (!mayChange && before != after) {
            throw new ForbiddenException("Only administrators can change whether a code needs a medical certificate");
        }
    }

    private static void requireAbsence(ShiftCodeKind kind) {
        if (kind != ShiftCodeKind.ABSENCE) {
            throw ValidationException.field("requiresCertificate", "Only an absence code can need a medical certificate");
        }
    }

    /**
     * {@code PATCH /shift-codes/{id}/requires-certificate} - the same in-place exception as {@link #updateKind}:
     * a classification of what the code is, not a term anyone worked under.
     */
    @Transactional
    public ShiftCode updateRequiresCertificate(String id, boolean requiresCertificate) {
        ShiftCodeEntity entity = shiftCodeRepository.findById(id).orElseThrow(() -> new NotFoundException("Shift code not found"));
        if (requiresCertificate) {
            requireAbsence(entity.getKind());
        }
        if (entity.isRequiresCertificate() != requiresCertificate) {
            entity.setRequiresCertificate(requiresCertificate);
            shiftCodeRepository.saveAndFlush(entity);
            auditLogService.record(
                    AuditAction.SHIFT_CODE_CERTIFICATE_CHANGED,
                    AuditEntityType.SHIFT_CODE,
                    entity.getId(),
                    "Code \"" + entity.getCode() + "\" " + (requiresCertificate ? "now needs" : "no longer needs") + " a medical certificate");
        }
        String creatorEmail = userRepository.findById(entity.getCreatedByUserId()).map(UserEntity::getEmail).orElse(null);
        return toDtoForApi(entity, creatorEmail);
    }

    /**
     * {@code PATCH /shift-codes/{id}/kind} - the one deliberate exception to a {@code ShiftCode}
     * row never being edited (see this class's own javadoc): {@code kind} classifies what a code
     * already is, not an agreed term a {@code RosterEntry} depends on staying frozen, so
     * correcting it later doesn't reinterpret what anyone actually worked or was paid. Exists
     * mainly to confirm {@link #computeSuggestedKind}'s guess for a code that predates this field.
     */
    @Transactional
    public ShiftCode updateKind(String id, ShiftCodeKind kind, String actorUserId) {
        ShiftCodeEntity entity = shiftCodeRepository.findById(id).orElseThrow(() -> new NotFoundException("Shift code not found"));
        validateKindShape(kind, entity.getStartTime1(), entity.getStartTime2(), entity.isCountsAsWorked());
        entity.setKind(kind);
        ShiftCodeEntity saved = shiftCodeRepository.saveAndFlush(entity);

        auditLogService.record(
                AuditAction.SHIFT_CODE_KIND_CHANGED,
                AuditEntityType.SHIFT_CODE,
                saved.getId(),
                "Kind for code \"" + saved.getCode() + "\" set to " + saved.getKind().getValue());

        String creatorEmail = userRepository.findById(saved.getCreatedByUserId()).map(UserEntity::getEmail).orElse(null);
        return toDtoForApi(saved, creatorEmail);
    }

    /**
     * {@code PATCH /shift-codes/{id}/display-color} - the second deliberate exception to a {@code
     * ShiftCode} row never being edited (see this class's own javadoc and {@link #updateKind}):
     * {@code displayColor} is presentation only, not an agreed term. Unlike {@code kind}, this may
     * also clear the row back to unset ({@code displayColor} null) - there is no "unconfirmed"
     * state to protect against reverting, so the caller is free to change their mind.
     */
    @Transactional
    public ShiftCode updateDisplayColor(String id, String displayColor, String actorUserId) {
        ShiftCodeEntity entity = shiftCodeRepository.findById(id).orElseThrow(() -> new NotFoundException("Shift code not found"));
        entity.setDisplayColor(displayColor);
        ShiftCodeEntity saved = shiftCodeRepository.saveAndFlush(entity);

        auditLogService.record(
                AuditAction.SHIFT_CODE_DISPLAY_COLOR_CHANGED,
                AuditEntityType.SHIFT_CODE,
                saved.getId(),
                "Display color for code \"" + saved.getCode() + "\" set to " + (displayColor != null ? displayColor : "unset"));

        String creatorEmail = userRepository.findById(saved.getCreatedByUserId()).map(UserEntity::getEmail).orElse(null);
        return toDtoForApi(saved, creatorEmail);
    }

    /**
     * {@code PATCH /shift-codes/{id}/active} - out of use, or back into it, in place like {@link #updateKind}: whether
     * a code is offered is not a term anyone worked under. Days that already have it keep it.
     */
    @Transactional
    public ShiftCode updateActive(String id, boolean active, boolean mayChangeCertificate) {
        ShiftCodeEntity entity = shiftCodeRepository.findById(id).orElseThrow(() -> new NotFoundException("Shift code not found"));
        String creatorEmail = userRepository.findById(entity.getCreatedByUserId()).map(UserEntity::getEmail).orElse(null);
        if (entity.isActive() == active) {
            return toDtoForApi(entity, creatorEmail);
        }
        if (entity.isRequiresCertificate() && !mayChangeCertificate) {
            throw new ForbiddenException("Only administrators can retire or bring back a code that needs a medical certificate");
        }
        List<ShiftCodeEntity> versions = shiftCodeRepository.findByStaffAreaAndCode(entity.getStaffArea(), entity.getCode());
        if (active) {
            if (versions.stream().anyMatch(ShiftCodeEntity::isActive)) {
                throw new ConflictException(entity.getCode() + " is already in use with other hours. Change it with Edit.");
            }
            if (versions.stream().anyMatch(v -> v.getEffectiveFrom().isAfter(entity.getEffectiveFrom()))) {
                throw new ConflictException("This is an old version of " + entity.getCode() + ". Bring back the latest one.");
            }
        } else {
            requireMayRetire(entity, versions);
        }
        entity.setActive(active);
        shiftCodeRepository.saveAndFlush(entity);
        auditLogService.record(
                active ? AuditAction.SHIFT_CODE_RESTORED : AuditAction.SHIFT_CODE_RETIRED,
                AuditEntityType.SHIFT_CODE,
                entity.getId(),
                (active ? "Brought back" : "Retired") + " code \"" + entity.getCode() + "\" (" + ShiftLabels.hours(entity) + ")");
        return toDtoForApi(entity, creatorEmail);
    }

    private void requireMayRetire(ShiftCodeEntity entity, List<ShiftCodeEntity> versions) {
        List<String> owners = employeePatternRepository.findByDefaultShiftCodeIdIn(versions.stream().map(ShiftCodeEntity::getId).toList()).stream()
                .map(EmployeePatternEntity::getEmployeeUserId)
                .toList();
        long patterns = userRepository.findAllById(owners).stream().filter(UserEntity::isActive).count();
        if (patterns > 0) {
            throw new ConflictException(entity.getCode() + " is the default code of " + patterns + " weekly pattern" + (patterns == 1 ? "" : "s")
                    + ". An administrator has to choose another one on the Patterns tab first.");
        }
        // The Today board shows whoever clocks in without a shift under OP; with none left they would not be shown at all.
        if (AttendanceService.OPEN_SCHEDULE_CODE.equals(entity.getCode()) && entity.getStaffArea() == null) {
            throw new ConflictException("OP can't be retired: Today shows people who clock in without a planned shift under it.");
        }
    }

    private static LocalTime parseTime(String value) {
        return value != null ? LocalTime.parse(value) : null;
    }

    /** An end before its start is on the next day ({@link ShiftTimes}) - only the last interval's, and never a whole day on. */
    private static void validateIntervals(LocalTime start1, LocalTime end1, LocalTime start2, LocalTime end2) {
        if ((start1 == null) != (end1 == null)) {
            throw new BadRequestException("Fill in both Start 1 and End 1, or leave both empty.");
        }
        if ((start2 == null) != (end2 == null)) {
            throw new BadRequestException("Fill in both Start 2 and End 2, or leave both empty.");
        }
        if (start2 != null && start1 == null) {
            throw new BadRequestException("Fill in Start 1 and End 1 before Start 2 and End 2.");
        }
        if (start1 != null && end1.equals(start1)) {
            throw new BadRequestException("Start 1 and End 1 can't be the same time.");
        }
        if (start2 != null && end2.equals(start2)) {
            throw new BadRequestException("Start 2 and End 2 can't be the same time.");
        }
        if (start2 != null && end1.isBefore(start1)) {
            throw new BadRequestException("End 1 must be after Start 1: only the second part of a split shift can end the next day.");
        }
        if (start2 != null && start2.isBefore(end1)) {
            throw new BadRequestException("Start 2 can't be before End 1: the parts of a split shift follow each other.");
        }
        if (start2 != null && end2.isBefore(start2) && end2.isAfter(start1)) {
            throw new BadRequestException("End 2 on the next day must be before Start 1: a shift can't be longer than 24 hours.");
        }
    }

    /**
     * {@code kind} must match the code's own interval shape - it names what the shape already
     * says, so a mismatch is a data-entry mistake, not a legitimate choice. {@code MORNING}/
     * {@code EVENING} are otherwise interchangeable here (both mean "exactly one interval") - the
     * distinction between the two is a human judgment this method doesn't referee.
     */
    private static void validateKindShape(ShiftCodeKind kind, LocalTime start1, LocalTime start2, boolean countsAsWorked) {
        boolean isSplit = start2 != null;
        boolean isSingleInterval = start1 != null && !isSplit;
        boolean isZeroInterval = start1 == null;
        switch (kind) {
            case SPLIT -> {
                if (!isSplit) throw new BadRequestException("A split shift needs both parts: Start 1 to End 1 and Start 2 to End 2.");
            }
            case MORNING, EVENING -> {
                if (!isSingleInterval) throw new BadRequestException((kind == ShiftCodeKind.MORNING ? "A morning" : "An evening") + " shift needs Start 1 and End 1 only.");
            }
            case OPEN_SCHEDULE -> {
                if (!isZeroInterval) throw new BadRequestException("An open schedule has no fixed hours: leave every time empty.");
                if (!countsAsWorked) throw new BadRequestException("An open schedule counts as worked: tick Counts as worked.");
            }
            case ABSENCE -> {
                if (!isZeroInterval) throw new BadRequestException("An absence has no hours: leave every time empty.");
                if (countsAsWorked) throw new BadRequestException("An absence can't count as worked: untick Counts as worked, or choose another kind.");
            }
        }
    }

    /**
     * A default guessed from the code's own shape, for {@code PATCH /shift-codes/{id}/kind} to
     * offer - never applied on its own (see {@code ShiftCode.suggestedKind}'s own openapi.yaml
     * description). Mirrors {@link #validateKindShape}'s own shape rules exactly, so a confirmed
     * suggestion always passes that same validation. The MORNING/EVENING split for a single
     * interval is a guess (before noon reads as morning) - the one part of this a person actually
     * has to look at and confirm, not just accept.
     */
    private static ShiftCodeKind computeSuggestedKind(ShiftCodeEntity e) {
        if (e.getStartTime2() != null) return ShiftCodeKind.SPLIT;
        if (e.getStartTime1() != null) return e.getStartTime1().isBefore(LocalTime.NOON) ? ShiftCodeKind.MORNING : ShiftCodeKind.EVENING;
        return e.isCountsAsWorked() ? ShiftCodeKind.OPEN_SCHEDULE : ShiftCodeKind.ABSENCE;
    }

    /**
     * A default guessed for `"9"`/`"9S"` specifically, for {@code PATCH
     * /shift-codes/{id}/display-color} to offer - never applied on its own (see {@code
     * ShiftCode.suggestedColor}'s own openapi.yaml description). Every other code has nothing to
     * guess from: nothing else in the source spreadsheet was ever told apart by cell colour.
     */
    private String computeSuggestedColorHex(ShiftCodeEntity e) {
        if (!("9".equals(e.getCode()) || "9S".equals(e.getCode()))) {
            return null;
        }
        return colorMappingRepository.findByResolvedCode(e.getCode()).stream()
                .max(Comparator.comparing(RosterImportShiftColorMappingEntity::getCreatedAt))
                .map(m -> FILL_COLOR_HEX.get(m.getFillColor()))
                .orElse(null);
    }

    /**
     * {@link #toDto} plus {@code suggestedColor} - kept out of the shared static method since
     * computing it needs a repository lookup, and every other caller of {@code toDto}
     * (RosterService, AttendanceService) renders many {@code ShiftCode}s at once without wanting
     * one extra query per row for a suggestion only this service's own endpoints surface.
     */
    private ShiftCode toDtoForApi(ShiftCodeEntity e, String createdByEmail) {
        ShiftCode dto = toDto(e, createdByEmail);
        if (e.getDisplayColor() == null) {
            String suggested = computeSuggestedColorHex(e);
            if (suggested != null) {
                dto.suggestedColor(suggested);
            }
        }
        return dto;
    }

    private Map<String, String> resolveCreatorEmails(List<ShiftCodeEntity> entities) {
        List<String> ids = entities.stream().map(ShiftCodeEntity::getCreatedByUserId).distinct().toList();
        return userRepository.findAllById(ids).stream().collect(Collectors.toMap(UserEntity::getId, UserEntity::getEmail));
    }

    /** Package-private so RosterService/EmployeePatternService can render a ShiftCode already loaded, without a second query. */
    static ShiftCode toDto(ShiftCodeEntity e, String createdByEmail) {
        ShiftCode dto = new ShiftCode(
                e.getId(), e.getCode(), e.isCountsAsWorked(), e.isPaid(), e.getEffectiveFrom().toString(), e.isActive(),
                createdByEmail, com.sunsetbeach.mapper.TimestampFormat.toUtc(e.getCreatedAt()), e.isRequiresCertificate());
        // Left undefined (not "present but null") when shared - same convention as the interval
        // fields below: JsonNullable.of(null) would mean "explicitly null" (isPresent() true),
        // which is a different JSON shape than omitting the key entirely.
        if (e.getStaffArea() != null) dto.staffArea(e.getStaffArea());
        if (e.getStartTime1() != null) dto.setStartTime1(org.openapitools.jackson.nullable.JsonNullable.of(e.getStartTime1().toString().substring(0, 5)));
        if (e.getEndTime1() != null) dto.setEndTime1(org.openapitools.jackson.nullable.JsonNullable.of(e.getEndTime1().toString().substring(0, 5)));
        if (e.getStartTime2() != null) dto.setStartTime2(org.openapitools.jackson.nullable.JsonNullable.of(e.getStartTime2().toString().substring(0, 5)));
        if (e.getEndTime2() != null) dto.setEndTime2(org.openapitools.jackson.nullable.JsonNullable.of(e.getEndTime2().toString().substring(0, 5)));
        if (e.getKind() != null) {
            dto.kind(e.getKind());
        } else {
            dto.suggestedKind(computeSuggestedKind(e));
        }
        if (e.getDisplayColor() != null) dto.displayColor(e.getDisplayColor());
        return dto;
    }
}
