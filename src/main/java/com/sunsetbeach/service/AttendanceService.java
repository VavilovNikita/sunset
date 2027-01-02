package com.sunsetbeach.service;

import com.sunsetbeach.entity.AttendanceDeviceEntity;
import com.sunsetbeach.entity.AttendancePunchEntity;
import com.sunsetbeach.entity.RosterEntryEntity;
import com.sunsetbeach.entity.ShiftCodeEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.model.AttendanceDayCorrectionInput;
import com.sunsetbeach.model.AttendanceDaySummary;
import com.sunsetbeach.model.AttendancePunch;
import com.sunsetbeach.model.AttendancePunchCreateInput;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.PunchDirection;
import com.sunsetbeach.model.PunchSource;
import com.sunsetbeach.model.ServerTime;
import com.sunsetbeach.model.ShiftInterval;
import com.sunsetbeach.model.TodayShiftState;
import com.sunsetbeach.model.TodayShiftStatus;
import com.sunsetbeach.repository.AttendancePunchRepository;
import com.sunsetbeach.repository.RosterEntryRepository;
import com.sunsetbeach.repository.ShiftCodeRepository;
import com.sunsetbeach.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * A raw punch stream, not paired sessions - see {@code AttendancePunch}'s own description for
 * why a split shift's four punches need no special handling on the write side, and why a missed
 * punch is left as an honestly "incomplete" day rather than guessed at, closed only by recording
 * another punch through {@link #recordPunch} with a note.
 */
@Service
public class AttendanceService {

    private static final Logger log = LoggerFactory.getLogger(AttendanceService.class);

    /** The open-schedule code an unrostered-but-punched employee is shown under on the today board. */
    static final String OPEN_SCHEDULE_CODE = "OP";

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final TransactionLock transactionLock;
    private final AttendancePunchRepository attendancePunchRepository;
    private final RosterEntryRepository rosterEntryRepository;
    private final ShiftCodeRepository shiftCodeRepository;
    private final ShiftCodeService shiftCodeService;
    private final AttendanceWorkDays workDays;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final Clock clock;
    private final Duration upcomingWindow;
    private final Duration punchDebounceWindow;

    public AttendanceService(
            AttendancePunchRepository attendancePunchRepository,
            RosterEntryRepository rosterEntryRepository,
            ShiftCodeRepository shiftCodeRepository,
            ShiftCodeService shiftCodeService,
            AttendanceWorkDays workDays,
            UserRepository userRepository,
            AuditLogService auditLogService,
            Clock clock,
            @Value("${app.attendance.upcoming-window-minutes:60}") long upcomingWindowMinutes,
            @Value("${app.attendance.punch-debounce-minutes:2}") long punchDebounceMinutes,
            TransactionLock transactionLock) {
        this.transactionLock = transactionLock;
        this.attendancePunchRepository = attendancePunchRepository;
        this.rosterEntryRepository = rosterEntryRepository;
        this.shiftCodeRepository = shiftCodeRepository;
        this.shiftCodeService = shiftCodeService;
        this.workDays = workDays;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.clock = clock;
        this.upcomingWindow = Duration.ofMinutes(upcomingWindowMinutes);
        this.punchDebounceWindow = Duration.ofMinutes(punchDebounceMinutes);
    }

    public List<AttendancePunch> list(String employeeUserId, LocalDate from, LocalDate to) {
        return list(employeeUserId, from, to, false);
    }

    /** {@code from..to} are work days ({@link AttendanceWorkDays}): a night's clock-out comes with the evening it closes. */
    @Transactional(readOnly = true)
    public List<AttendancePunch> list(String employeeUserId, LocalDate from, LocalDate to, boolean includeVoided) {
        UserEntity employee = userRepository.findById(employeeUserId).orElseThrow(() -> new NotFoundException("Employee not found"));
        List<AttendancePunch> punches = new ArrayList<>();
        workDays.forEmployee(employeeUserId, from, to).forEach((day, dayPunches) -> punches.addAll(toDtos(day, dayPunches, employee)));
        if (includeVoided) {
            // A voided punch is not paired with anything any more. It is shown on the day whose correction voided it;
            // one voided before that was recorded (or by the system) was of its own calendar day.
            Map<LocalDate, List<AttendancePunchEntity>> voided = attendancePunchRepository
                    .findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(employeeUserId, from.atStartOfDay(), to.plusDays(2).atStartOfDay()).stream()
                    .filter(AttendancePunchEntity::isVoided)
                    .collect(Collectors.groupingBy(p -> p.getWorkDate() != null ? p.getWorkDate() : p.getPunchAt().toLocalDate()));
            voided.forEach((day, dayPunches) -> {
                if (!day.isBefore(from) && !day.isAfter(to)) punches.addAll(toDtos(day, dayPunches, employee));
            });
        }
        punches.sort(java.util.Comparator.comparing(AttendancePunch::getPunchAt));
        return punches;
    }

    private List<AttendancePunch> toDtos(LocalDate day, List<AttendancePunchEntity> entities, UserEntity employee) {
        Map<String, String> emails = resolveEmails(entities.stream()
                .flatMap(e -> java.util.stream.Stream.of(e.getRecordedByUserId(), e.getVoidedByUserId()))
                .filter(java.util.Objects::nonNull).distinct().toList());
        return toDtos(day, entities, employee, emails);
    }

    /** One work day's punches, live or voided ones. A live punch carries the direction its place in the day gives it. */
    private List<AttendancePunch> toDtos(LocalDate day, List<AttendancePunchEntity> entities, UserEntity employee, Map<String, String> emails) {
        List<AttendancePunch> dtos = new ArrayList<>();
        for (int i = 0; i < entities.size(); i++) {
            AttendancePunchEntity e = entities.get(i);
            PunchDirection direction = e.isVoided() ? e.getDirection() : AttendancePunchPairing.directionAt(entities, i);
            dtos.add(toDto(e, day, direction, employee, emails.get(e.getRecordedByUserId()), emails.get(e.getVoidedByUserId())));
        }
        return dtos;
    }

    /**
     * {@code PUT /attendance/day} - replaces one employee's punches for one hotel-local day, with
     * the old ones kept as history. See that endpoint's openapi description for the contract. All
     * of it is one transaction: either every old punch is voided and every new one recorded, or
     * nothing changes. Times arrive as {@code HH:mm} <em>hotel</em> time and are combined with the
     * date here, on the server, so what a manager's own device clock or time zone says never
     * enters into it. Directions are not trusted from the caller - they alternate IN/OUT in time
     * order, the same positional rule {@link AttendancePunchPairing} reads them by.
     *
     * <p>The day is a <em>work day</em> ({@link AttendanceWorkDays}): a time earlier on the clock than the one before it
     * is the next morning ({@link #correctedTimes}). What is recorded, and what is voided, is pinned to the day the
     * administrator named, whatever the roster says later. A live punch inside the corrected span that the rule had put
     * on a neighbouring day is part of this day too and is replaced with it; times that would run into what is left of
     * the neighbouring days are refused, or the same minutes would count twice.
     *
     * <p>Every live punch of the day is voided and re-recorded even when only one time changed:
     * a day's versions then stay clean sets (what a correction replaced / what it recorded), which
     * is what lets the history be shown, and rolled back to, as whole versions. The cost is that
     * an untouched scanner punch reappears as a {@code MANUAL} copy; the original stays, voided,
     * with its source and device.
     */
    @Transactional
    public List<AttendancePunch> correctDay(AttendanceDayCorrectionInput input, String actorUserId) {
        UserEntity employee = userRepository.findById(input.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        UserEntity actor = userRepository.findById(actorUserId).orElseThrow(() -> new NotFoundException("Actor not found"));
        String reason = input.getReason() == null ? "" : input.getReason().trim();
        if (reason.isEmpty()) {
            throw ValidationException.field("reason", "Say why the day is being corrected");
        }
        // Two corrections of one person run one after the other, or both would record their own set of punches.
        transactionLock.hold("attendance-day:" + employee.getId());
        LocalDate day;
        try {
            day = LocalDate.parse(input.getDate());
        } catch (java.time.format.DateTimeParseException e) {
            throw ValidationException.field("date", "Write the date like 2026-10-05.");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        List<LocalDateTime> newTimes = correctedTimes(day, input.getTimes());
        if (!newTimes.isEmpty() && newTimes.get(newTimes.size() - 1).isAfter(now)) {
            throw ValidationException.field("times", "A punch can't be recorded in the future");
        }

        var around = workDays.forEmployee(employee.getId(), day.minusDays(1), day.plusDays(1));
        List<AttendancePunchEntity> current = new ArrayList<>(around.getOrDefault(day, List.of()));
        if (!newTimes.isEmpty()) {
            LocalDateTime first = newTimes.get(0);
            LocalDateTime last = newTimes.get(newTimes.size() - 1);
            for (LocalDate neighbour : List.of(day.minusDays(1), day.plusDays(1))) {
                for (AttendancePunchEntity punch : around.getOrDefault(neighbour, List.of())) {
                    LocalDateTime at = punch.getPunchAt().truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
                    boolean inside = !at.isBefore(first) && !at.isAfter(last);
                    if (inside && punch.getWorkDate() == null) {
                        current.add(punch);
                    } else if (inside || (neighbour.isBefore(day) ? at.isAfter(last) : at.isBefore(first))) {
                        throw ValidationException.field("times", "These times run into " + DateText.date(neighbour) + ", which has a punch at "
                                + at.toLocalTime().format(TIME_FORMAT) + ". Correct that day first.");
                    }
                }
            }
            current.sort(java.util.Comparator.comparing(AttendancePunchEntity::getPunchAt));
        }
        List<LocalDateTime> currentMinutes = current.stream().map(p -> p.getPunchAt().truncatedTo(java.time.temporal.ChronoUnit.MINUTES)).toList();
        if (currentMinutes.equals(newTimes)) {
            throw ValidationException.field("times", "These are already the day's punches - nothing to correct");
        }

        String correctionId = java.util.UUID.randomUUID().toString();
        LocalDateTime voidedAt = TimestampFormat.nowUtc(clock);
        for (AttendancePunchEntity punch : current) {
            punch.voidBy(actorUserId, correctionId, reason, voidedAt);
            punch.setWorkDate(day);
        }
        attendancePunchRepository.saveAll(current);

        List<AttendancePunchEntity> recorded = new ArrayList<>();
        for (int i = 0; i < newTimes.size(); i++) {
            AttendancePunchEntity entity = new AttendancePunchEntity();
            entity.setEmployeeUserId(employee.getId());
            entity.setPunchAt(newTimes.get(i));
            entity.setWorkDate(day);
            entity.setDirection(i % 2 == 0 ? PunchDirection.IN : PunchDirection.OUT);
            entity.setSource(PunchSource.MANUAL);
            entity.setRecordedByUserId(actorUserId);
            entity.setNote(reason);
            entity.setCorrectionId(correctionId);
            recorded.add(entity);
        }
        List<AttendancePunchEntity> saved = attendancePunchRepository.saveAllAndFlush(recorded);

        auditLogService.record(
                AuditAction.ATTENDANCE_DAY_CORRECTED,
                AuditEntityType.ATTENDANCE_PUNCH,
                correctionId,
                "Corrected " + employee.getName() + "'s punches on " + DateText.date(day) + ": " + describeTimes(day, current.stream().map(AttendancePunchEntity::getPunchAt).toList())
                        + " -> " + describeTimes(day, newTimes) + " (" + current.size() + " voided, " + saved.size() + " recorded). Reason: " + reason);

        return toDtos(day, saved, employee);
    }

    /**
     * {@code HH:mm} hotel times of one work day, in the order they happened. One that is earlier on the clock than the
     * one before it is the next morning, and so is everything after it - once, before noon and before the first time
     * (a day is under 24 hours), so two times typed the wrong way round are still refused and not read as a night.
     */
    private static List<LocalDateTime> correctedTimes(LocalDate day, List<String> times) {
        List<LocalDateTime> result = new ArrayList<>();
        LocalDate date = day;
        LocalTime first = null;
        LocalTime previous = null;
        for (String text : times) {
            if (text == null) {
                throw ValidationException.field("times", "Fill in every time, or remove the empty one.");
            }
            LocalTime time = LocalTime.parse(text);
            if (previous != null && time.isBefore(previous) && date.equals(day)) {
                date = day.plusDays(1);
            } else if (previous != null && !time.isAfter(previous)) {
                throw wrongOrder();
            }
            if (first == null) first = time;
            if (date.isAfter(day) && (!time.isBefore(first) || !time.isBefore(LocalTime.NOON))) {
                throw wrongOrder();
            }
            result.add(date.atTime(time));
            previous = time;
        }
        return result;
    }

    private static ValidationException wrongOrder() {
        return ValidationException.field(
                "times", "Times must be in increasing order, with no repeats. A clock-out after midnight goes last and is before 12:00 the next day.");
    }

    private static String describeTimes(LocalDate day, List<LocalDateTime> times) {
        return times.isEmpty()
                ? "no punches"
                : times.stream().map(t -> t.toLocalTime().format(TIME_FORMAT) + (t.toLocalDate().isAfter(day) ? " (next day)" : ""))
                        .collect(Collectors.joining(", "));
    }

    /**
     * Records a punch by hand (MANAGER+ only in v1 - see this endpoint's own openapi
     * description for why employee self-service is a separate decision). Also the mechanism
     * behind closing an incomplete day: a correction is just another punch, with a note, using
     * {@code ATTENDANCE_PUNCH_CORRECTED} instead of {@code ATTENDANCE_PUNCH_RECORDED} for its
     * own audit entry whenever this punch resolves a day that was previously incomplete (an odd
     * count before this one is added).
     */
    @Transactional
    public AttendancePunch recordPunch(AttendancePunchCreateInput input, String actorUserId) {
        UserEntity employee = userRepository.findById(input.getEmployeeUserId()).orElseThrow(() -> new NotFoundException("Employee not found"));
        UserEntity actor = userRepository.findById(actorUserId).orElseThrow(() -> new NotFoundException("Actor not found"));

        // punchAt is stored as clock-zone (Bangkok) wall-clock, the same denomination a SCANNER
        // row already has and every day/interval comparison in this module assumes - convert the
        // input's real instant into that zone rather than keeping whatever offset's digits it
        // arrived with (the frontend sends a UTC "Z" instant).
        LocalDateTime punchAt = input.getPunchAt().atZoneSameInstant(clock.getZone()).toLocalDateTime();
        // A hand-recorded punch records something that already happened - one later than right now
        // would count hours nobody has worked yet. Same "now" as every other read here: the shared
        // Clock, so a +07:00 and a UTC "Z" input for the same instant get the same answer.
        if (punchAt.isAfter(LocalDateTime.now(clock))) {
            throw ValidationException.field("punchAt", "A punch can't be recorded in the future");
        }
        AttendanceWorkDays.Placement placement = workDays.placementOf(employee.getId(), punchAt);
        LocalDate day = placement.day();
        boolean closesAnIncompleteDay = (placement.earlier() + placement.later()) % 2 == 1;

        AttendancePunchEntity entity = new AttendancePunchEntity();
        entity.setEmployeeUserId(employee.getId());
        entity.setPunchAt(punchAt);
        entity.setDirection(input.getDirection());
        entity.setSource(PunchSource.MANUAL);
        entity.setRecordedByUserId(actorUserId);
        entity.setNote(input.getNote().orElse(null));
        AttendancePunchEntity saved = attendancePunchRepository.saveAndFlush(entity);

        auditLogService.record(
                closesAnIncompleteDay ? AuditAction.ATTENDANCE_PUNCH_CORRECTED : AuditAction.ATTENDANCE_PUNCH_RECORDED,
                AuditEntityType.ATTENDANCE_PUNCH,
                saved.getId(),
                (closesAnIncompleteDay ? "Corrected " : "Recorded ") + employee.getName() + "'s " + saved.getDirection().getValue() + " punch at "
                        + punchAt.format(TIME_FORMAT) + " on " + DateText.date(punchAt.toLocalDate()));

        return toDto(saved, day, saved.getDirection(), employee, actor.getEmail(), null);
    }

    /**
     * Writes one {@code SCANNER}-sourced punch - the write path a device poll calls once per raw
     * record read off a terminal. Idempotent by construction, not by convention: {@code
     * (deviceId, enrollmentNumber, punchAt)} is a unique triple (see V75), and this method checks
     * for that triple before writing rather than writing and catching the violation - a caught
     * {@code DataIntegrityViolationException} still leaves the surrounding Spring transaction
     * marked rollback-only (JPA's own flush failure poisons it before a {@code catch} block ever
     * runs, regardless of {@code REQUIRES_NEW}; the transaction, not just the Java exception, has
     * to be dealt with), so for the *expected* case - a device resending a record after a network
     * drop, a restart, or a re-read of the same window - checking first is what actually lets this
     * method return normally instead of throwing {@code UnexpectedRollbackException} on every
     * re-send. The unique index stays as a real, database-enforced backstop for whatever this
     * check can't see (two overlapping polls, say); that genuinely-unexpected case is allowed to
     * throw and fail the one record, same as any other DB hiccup.
     *
     * <p>{@code REQUIRES_NEW}, so one record's own transaction can never be the reason another
     * record's write doesn't happen - a poll ingests many records in one pass, and every one of
     * them has to stand alone for that to hold, the same isolation reason
     * {@code AuditLogService.record} already documents for itself.
     *
     * <p>An enrollment number the device reports that matches no {@code User} is not ingested at
     * all - see {@code User.enrollmentNumber}'s own description: without one, nothing here can
     * say who this punch belongs to, and a punch attributed to nobody is worse than a punch not
     * recorded yet, which can still be backfilled once the number is assigned.
     *
     * <p><b>Direction is decided here, from this employee's own punch history, never from {@code
     * reportedDirection}.</b> A live K60 was found labeling three consecutive same-day scans all
     * "In" - the device's raw per-record punch byte can't be trusted as the source of truth (see
     * {@code ZkTerminalClientImpl#directionOf}'s own javadoc). Every prior punch of the same work day - {@link
     * AttendanceWorkDays}, so a scan at 06:00 after a night counts with the evening before - is fetched (any {@code
     * PunchSource} - a manual correction earlier in the day still counts), and an even
     * count before this one (0, 2, 4, ...) makes this one {@code IN}, an odd count makes it {@code OUT} -
     * the same alternation {@code AttendancePunchPairing} and {@code recordPunch}'s own {@code
     * closesAnIncompleteDay} already assume elsewhere; this is what makes that assumption actually
     * true at write time. {@code reportedDirection} is kept only as a diagnostic hint: a
     * disagreement is logged at WARN (not thrown, not skipped) since it's the only ongoing signal
     * toward eventually learning what that raw byte really encodes.
     *
     * <p>Before direction is even computed, a debounce check guards against a misread fingerprint
     * or a habitual double-tap: if this employee has any punch - earlier or later, live or voided -
     * less than {@link #punchDebounceWindow} from {@code deviceTimestamp}, this record is treated
     * as an accidental repeat - not inserted, returned as {@link
     * DeviceIngestResult#IGNORED_DUPLICATE_SCAN} - rather than being ingested and flipping every
     * later punch's parity for the rest of the day. All of them and not only the latest, because an
     * ignored repeat is not stored: every full read of the terminal brings it back, by then usually
     * with a later punch already on record. This only applies to device ingestion; {@link
     * #recordPunch} is a deliberate human
     * action and is never debounced.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public DeviceIngestResult ingestDevicePunch(
            AttendanceDeviceEntity device, int enrollmentNumber, LocalDateTime deviceTimestamp, PunchDirection reportedDirection) {
        UserEntity employee = userRepository.findByEnrollmentNumber(enrollmentNumber).orElse(null);
        if (employee == null) {
            return DeviceIngestResult.UNKNOWN_ENROLLMENT_NUMBER;
        }
        if (attendancePunchRepository.existsByDeviceIdAndEnrollmentNumberAndPunchAt(device.getId(), enrollmentNumber, deviceTimestamp)) {
            return DeviceIngestResult.DUPLICATE;
        }

        // Voided punches count here: a repeat of a scan somebody corrected away is still a repeat.
        Optional<LocalDateTime> near = attendancePunchRepository
                .findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(
                        employee.getId(), deviceTimestamp.minus(punchDebounceWindow), deviceTimestamp.plus(punchDebounceWindow))
                .stream()
                .map(AttendancePunchEntity::getPunchAt)
                .filter(at -> Duration.between(at, deviceTimestamp).abs().compareTo(punchDebounceWindow) < 0)
                .findFirst();
        if (near.isPresent()) {
            // debug: a terminal read in full brings every old repeat back on each poll. The poll logs their count.
            log.debug(
                    "Ignoring a likely double-scan for {} (enrollment {}): {} is within {} of the punch at {}", employee.getName(), enrollmentNumber,
                    deviceTimestamp, punchDebounceWindow, near.get());
            return DeviceIngestResult.IGNORED_DUPLICATE_SCAN;
        }

        AttendanceWorkDays.Placement placement = workDays.placementOf(employee.getId(), deviceTimestamp);
        PunchDirection computedDirection = placement.earlier() % 2 == 0 ? PunchDirection.IN : PunchDirection.OUT;
        if (reportedDirection != null && reportedDirection != computedDirection) {
            log.warn(
                    "Device {} reported {} as the direction for enrollment {} at {}, but this employee's punch history today says {} - trusting "
                            + "the computed direction",
                    device.getName(), reportedDirection, enrollmentNumber, deviceTimestamp, computedDirection);
        }

        AttendancePunchEntity entity = new AttendancePunchEntity();
        entity.setEmployeeUserId(employee.getId());
        entity.setPunchAt(deviceTimestamp);
        entity.setDirection(computedDirection);
        entity.setSource(PunchSource.SCANNER);
        entity.setDeviceId(device.getId());
        entity.setEnrollmentNumber(enrollmentNumber);
        attendancePunchRepository.saveAndFlush(entity);
        if (placement.later() > 0) {
            realignScannerDirections(employee.getId(), placement.day());
        }
        return DeviceIngestResult.INGESTED;
    }

    /** A punch stored after a later one shifts the parity of what follows it. A MANUAL direction was a person's choice and stays. */
    private void realignScannerDirections(String employeeUserId, LocalDate day) {
        List<AttendancePunchEntity> punches = workDays.forEmployee(employeeUserId, day, day).getOrDefault(day, List.of());
        for (int i = 0; i < punches.size(); i++) {
            if (punches.get(i).getSource() == PunchSource.SCANNER) {
                punches.get(i).setDirection(i % 2 == 0 ? PunchDirection.IN : PunchDirection.OUT);
            }
        }
        attendancePunchRepository.saveAll(punches);
    }

    /**
     * Planned vs. actual, one day per row. {@code shiftCode} is null on a day off (no
     * {@code RosterEntry}) - distinct from {@code OP}, which has a shift code but an empty
     * {@code plannedIntervals}, so a genuinely open day never shows a fabricated zero planned.
     */
    @Transactional(readOnly = true)
    public List<AttendanceDaySummary> summary(String employeeUserId, int year, int month) {
        UserEntity employee = userRepository.findById(employeeUserId).orElseThrow(() -> new NotFoundException("Employee not found"));
        YearMonth ym = HotelDay.requireSensibleMonth(year, month);
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();

        LocalDateTime now = LocalDateTime.now(clock);

        // One day more than is shown: whether the last night is over depends on the shift after it.
        List<RosterEntryEntity> entries = rosterEntryRepository.findByEmployeeUserIdAndDateBetween(employeeUserId, from, to.plusDays(1));
        Map<LocalDate, RosterEntryEntity> entryByDate = entries.stream().collect(Collectors.toMap(RosterEntryEntity::getDate, e -> e));
        Map<String, ShiftCodeEntity> shiftCodesById =
                shiftCodeRepository.findAllById(entries.stream().map(RosterEntryEntity::getShiftCodeId).distinct().toList()).stream()
                        .collect(Collectors.toMap(ShiftCodeEntity::getId, s -> s));

        Map<LocalDate, List<AttendancePunchEntity>> punchesByDate = workDays.forEmployee(employeeUserId, from, to);
        Map<String, String> recorderEmails = resolveEmails(punchesByDate.values().stream().flatMap(List::stream).map(AttendancePunchEntity::getRecordedByUserId).filter(java.util.Objects::nonNull).distinct().toList());

        List<AttendanceDaySummary> summaries = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            RosterEntryEntity entry = entryByDate.get(date);
            ShiftCodeEntity shiftCode = entry != null ? shiftCodesById.get(entry.getShiftCodeId()) : null;

            List<ShiftInterval> plannedIntervals = new ArrayList<>();
            if (shiftCode != null) {
                if (shiftCode.getStartTime1() != null) {
                    plannedIntervals.add(new ShiftInterval(shiftCode.getStartTime1().format(TIME_FORMAT), shiftCode.getEndTime1().format(TIME_FORMAT)));
                }
                if (shiftCode.getStartTime2() != null) {
                    plannedIntervals.add(new ShiftInterval(shiftCode.getStartTime2().format(TIME_FORMAT), shiftCode.getEndTime2().format(TIME_FORMAT)));
                }
            }

            List<AttendancePunchEntity> dayPunches = punchesByDate.getOrDefault(date, List.of());
            List<AttendancePunch> punchDtos = toDtos(date, dayPunches, employee, recorderEmails);

            boolean incomplete = dayPunches.size() % 2 != 0;
            // Null (not present), not zero, when there is no complete IN/OUT pair yet - a lone
            // opening punch has nothing to total, not a total that happens to be 0. A day with a
            // trailing unpaired punch (3, 5, ...) still totals whatever pairs did complete,
            // alongside incomplete=true - the two facts aren't mutually exclusive.
            Integer workedMinutes = dayPunches.size() < 2 ? null : AttendancePunchPairing.sumWorkedMinutes(dayPunches);

            RosterEntryEntity nextEntry = entryByDate.get(date.plusDays(1));
            boolean over = AttendanceWorkDays.isOver(date, shiftCode, nextEntry == null ? null : shiftCodesById.get(nextEntry.getShiftCodeId()), incomplete, now);
            AttendanceDaySummary daySummary = new AttendanceDaySummary(date.toString(), plannedIntervals, punchDtos, incomplete, over);
            if (shiftCode != null) {
                daySummary.shiftCode(ShiftCodeService.toDto(shiftCode, null));
            }
            if (workedMinutes != null) {
                daySummary.workedMinutes(workedMinutes);
            }
            summaries.add(daySummary);
        }
        return summaries;
    }

    /**
     * "Who's on shift right now" - {@code GET /attendance/today}. One row per employee with a
     * {@code countsAsWorked} {@code RosterEntry} today; an {@code ABSENCE}-kind entry ({@code PH})
     * and an employee with no entry today are both simply absent, the same "a day off is the
     * absence of a row" convention {@code RosterEntry} itself already uses. See {@code
     * TodayShiftState}'s own openapi.yaml description for exactly how each state is derived - this
     * method (and {@link #toTodayShiftStatus}) is the one place that logic lives, matching today's
     * punches to the shift code's own interval(s) positionally, the same rule {@code
     * RosterExportService#writeLateAndLeftEarlyRows} already uses for its "Late & anomalies" sheet.
     *
     * <p>Plus one display-time fallback: someone with no {@code RosterEntry} at all today who has
     * punched today is shown as if rostered on {@code OP} ({@code unscheduled: true}) - see {@code
     * TodayShiftStatus}'s own openapi.yaml description. Nothing is written for them: the roster,
     * its coverage counts and every report's planned side stay what a manager actually planned,
     * while the punches themselves already count toward actuals on their own. An {@code ABSENCE}
     * entry still keeps someone off the board, punched or not - that is a plan, not a gap in one.
     *
     * <p>Yesterday's night shift is still somebody's shift at 02:00: while it runs, and after its end for as long as the
     * employee has not clocked out ({@link AttendanceWorkDays#nightClosesUntil}), their row is that shift and not today's
     * ({@code date} says which). One row per employee, always.
     *
     * <p>A deactivated employee is never on the board, rostered or punched. This only hides them:
     * their entries and punches are untouched, so reactivating brings today's shift back. The
     * notification scan and block notifications read this board, so they follow.
     */
    @Transactional(readOnly = true)
    public List<TodayShiftStatus> getTodayShiftBoard() {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);

        LocalDate yesterday = today.minusDays(1);
        Map<LocalDate, List<RosterEntryEntity>> entriesByDate = rosterEntryRepository.findByDateBetween(yesterday, today).stream()
                .collect(Collectors.groupingBy(RosterEntryEntity::getDate));
        List<RosterEntryEntity> entries = entriesByDate.getOrDefault(today, List.of());
        Map<String, ShiftCodeEntity> shiftCodesById = shiftCodeRepository
                .findAllById(entriesByDate.values().stream().flatMap(List::stream).map(RosterEntryEntity::getShiftCodeId).distinct().toList()).stream()
                .collect(Collectors.toMap(ShiftCodeEntity::getId, s -> s));
        var punches = workDays.forEveryone(yesterday, today);

        Map<String, ShiftCodeEntity> codeToday = new java.util.HashMap<>();
        entries.forEach(e -> codeToday.put(e.getEmployeeUserId(), shiftCodesById.get(e.getShiftCodeId())));
        List<RosterEntryEntity> nightEntries = entriesByDate.getOrDefault(yesterday, List.of()).stream()
                .filter(e -> {
                    ShiftCodeEntity code = shiftCodesById.get(e.getShiftCodeId());
                    boolean open = AttendancePunchPairing.hasTrailingUnmatchedIn(punchesOn(punches, e.getEmployeeUserId(), yesterday));
                    return code.isCountsAsWorked() && ShiftTimes.crossesMidnight(code)
                            && !AttendanceWorkDays.isOver(yesterday, code, codeToday.get(e.getEmployeeUserId()), open, now);
                })
                .toList();
        Set<String> onTheNight = nightEntries.stream().map(RosterEntryEntity::getEmployeeUserId).collect(Collectors.toSet());
        List<RosterEntryEntity> workingEntries = java.util.stream.Stream.concat(
                        nightEntries.stream(),
                        entries.stream().filter(e -> shiftCodesById.get(e.getShiftCodeId()).isCountsAsWorked() && !onTheNight.contains(e.getEmployeeUserId())))
                .toList();

        List<String> unscheduledIds = punches.keySet().stream()
                .filter(id -> !codeToday.containsKey(id) && !onTheNight.contains(id) && !punchesOn(punches, id, today).isEmpty())
                .toList();
        if (workingEntries.isEmpty() && unscheduledIds.isEmpty()) {
            return List.of();
        }

        List<String> employeeIds = new ArrayList<>(workingEntries.stream().map(RosterEntryEntity::getEmployeeUserId).toList());
        employeeIds.addAll(unscheduledIds);
        Map<String, UserEntity> employees =
                userRepository.findAllById(employeeIds).stream().collect(Collectors.toMap(UserEntity::getId, u -> u));

        List<TodayShiftStatus> board = new ArrayList<>();
        for (RosterEntryEntity entry : workingEntries) {
            UserEntity employee = employees.get(entry.getEmployeeUserId());
            // Deactivated (or missing) employees are hidden, not deleted: their entries and punches stay.
            if (employee == null || !employee.isActive()) continue;
            ShiftCodeEntity shiftCode = shiftCodesById.get(entry.getShiftCodeId());
            board.add(toTodayShiftStatus(employee, shiftCode, punchesOn(punches, employee.getId(), entry.getDate()), entry.getDate(), now).unscheduled(false));
        }
        for (String employeeId : unscheduledIds) {
            UserEntity employee = employees.get(employeeId);
            if (employee == null || !employee.isActive()) continue;
            Optional<ShiftCodeEntity> op = shiftCodeService.resolveActive(employee.getStaffArea(), OPEN_SCHEDULE_CODE);
            if (op.isEmpty()) {
                log.warn("{} punched today with no roster entry, but no active {} shift code exists to show them under", employee.getName(), OPEN_SCHEDULE_CODE);
                continue;
            }
            board.add(toTodayShiftStatus(employee, op.get(), punchesOn(punches, employeeId, today), today, now).unscheduled(true));
        }
        return board;
    }

    private static List<AttendancePunchEntity> punchesOn(
            Map<String, java.util.NavigableMap<LocalDate, List<AttendancePunchEntity>>> punches, String employeeId, LocalDate day) {
        var days = punches.get(employeeId);
        return days == null ? List.of() : days.getOrDefault(day, List.of());
    }

    /**
     * A diagnostic read of the injected {@link #clock}, not a fresh {@code Instant.now()} - see
     * {@code ServerTime}'s own openapi.yaml description for why this can never disagree with
     * what "today"/"now" resolves to everywhere else in this service.
     */
    public ServerTime getServerTime() {
        return new ServerTime(OffsetDateTime.now(clock), clock.getZone().getId());
    }

    /**
     * One employee's live state - see {@code TodayShiftState}'s own openapi.yaml description for
     * the rules this implements. {@code OPEN_SCHEDULE} (no intervals) only ever reaches three of
     * the eight states; a fixed-interval code (1 or 2) walks to the first interval nobody was
     * present for ({@link AttendancePunchPairing#presenceIn} - a pair or an open IN covers every
     * interval it overlaps, the same rule the export and the notification scan use).
     */
    private TodayShiftStatus toTodayShiftStatus(
            UserEntity employee, ShiftCodeEntity shiftCode, List<AttendancePunchEntity> dayPunches, LocalDate date, LocalDateTime now) {
        List<ShiftTimes.Interval> intervals = ShiftTimes.on(date, shiftCode);

        boolean hasTrailingUnmatchedIn = AttendancePunchPairing.hasTrailingUnmatchedIn(dayPunches);
        // First interval nobody was present for - "present" is AttendancePunchPairing#presenceIn, shared with
        // the notification scan and the export, so a pair spanning both halves of a split shift covers both.
        int firstUncovered = intervals.size();
        for (int i = 0; i < intervals.size(); i++) {
            if (AttendancePunchPairing.presenceIn(dayPunches, intervals.get(i).start(), intervals.get(i).end(), now).isEmpty()) {
                firstUncovered = i;
                break;
            }
        }

        TodayShiftState state;
        LocalDateTime referenceTime;

        if (intervals.isEmpty()) {
            // OPEN_SCHEDULE (OP) - no fixed interval, so only these three states are reachable.
            if (dayPunches.isEmpty()) {
                state = TodayShiftState.NOT_YET_ARRIVED;
                referenceTime = null;
            } else if (hasTrailingUnmatchedIn) {
                state = TodayShiftState.ON_SHIFT;
                referenceTime = dayPunches.get(dayPunches.size() - 1).getPunchAt();
            } else {
                state = TodayShiftState.FINISHED;
                referenceTime = dayPunches.get(dayPunches.size() - 1).getPunchAt();
            }
        } else if (hasTrailingUnmatchedIn) {
            state = TodayShiftState.ON_SHIFT;
            referenceTime = dayPunches.get(dayPunches.size() - 1).getPunchAt();
        } else if (firstUncovered == intervals.size() && !dayPunches.isEmpty()) {
            state = TodayShiftState.FINISHED;
            referenceTime = dayPunches.get(dayPunches.size() - 1).getPunchAt();
        } else {
            LocalDateTime intervalStart = intervals.get(firstUncovered).start();
            LocalDateTime intervalEnd = intervals.get(firstUncovered).end();
            LocalDateTime upcomingFrom = intervalStart.minus(upcomingWindow);

            if (firstUncovered > 0 && now.isBefore(upcomingFrom)) {
                // Split shift only: interval 1 is already done, interval 2 isn't due for a while -
                // distinct from SCHEDULED so a returning employee never reads as not-yet-arrived.
                state = TodayShiftState.BETWEEN_SHIFTS;
            } else if (now.isBefore(upcomingFrom)) {
                state = TodayShiftState.SCHEDULED;
            } else if (now.isBefore(intervalStart)) {
                state = TodayShiftState.ARRIVING_SOON;
            } else if (!now.isAfter(intervalEnd)) {
                state = TodayShiftState.LATE;
            } else {
                state = TodayShiftState.MISSED;
            }
            referenceTime = intervalStart;
        }

        TodayShiftStatus dto = new TodayShiftStatus(employee.getId(), employee.getName(), date.toString(), ShiftCodeService.toDto(shiftCode, null), state);
        if (employee.getStaffArea() != null) dto.staffArea(employee.getStaffArea());
        dto.noTerminalPin(employee.getEnrollmentNumber() == null);
        // Every branch above leaves referenceTime as clock-zone (Bangkok) wall-clock - punchAt and
        // the interval starts alike - so it's zoned here once, never TimestampFormat.toUtc(), which
        // would only label those digits as UTC (see that utility's own javadoc).
        if (referenceTime != null) dto.referenceTime(referenceTime.atZone(clock.getZone()).toOffsetDateTime());
        return dto;
    }

    private Map<String, String> resolveEmails(List<String> userIds) {
        if (userIds.isEmpty()) {
            // Not Map.of(): every caller looks this map up by a SCANNER punch's own
            // recordedByUserId, which is null by design (see AttendancePunch's own description) -
            // Map.of()'s get(null) throws NPE (it validates its key argument like every other
            // Map.of() method), where Collections.emptyMap() - like the populated HashMap the
            // branch below already returns - just answers null for a key that isn't there.
            return java.util.Collections.emptyMap();
        }
        return userRepository.findAllById(userIds).stream().collect(Collectors.toMap(UserEntity::getId, UserEntity::getEmail));
    }

    private AttendancePunch toDto(
            AttendancePunchEntity e, LocalDate workDate, PunchDirection direction, UserEntity employee, String recordedByEmail, String voidedByEmail) {
        // punchAt is clock-zone wall-clock (see recordPunch), so it's zoned, not toUtc()-labeled;
        // createdAt is Hibernate-populated UTC, which is exactly what toUtc() is for.
        AttendancePunch dto = new AttendancePunch(
                e.getId(), e.getEmployeeUserId(), employee.getName(), e.getPunchAt().atZone(clock.getZone()).toOffsetDateTime(), workDate.toString(), direction, e.getSource(),
                TimestampFormat.toUtc(e.getCreatedAt()));
        dto.setEmployeeEmail(employee.getEmail());
        if (recordedByEmail != null) {
            dto.recordedByEmail(recordedByEmail);
        }
        if (e.getNote() != null) {
            dto.note(e.getNote());
        }
        if (e.getCorrectionId() != null) {
            dto.correctionId(e.getCorrectionId());
        }
        if (e.isVoided()) {
            dto.voidedAt(TimestampFormat.toUtc(e.getVoidedAt()));
            dto.voidReason(e.getVoidReason());
            dto.voidedByCorrectionId(e.getVoidedByCorrectionId());
            if (voidedByEmail != null) dto.voidedByEmail(voidedByEmail);
        }
        return dto;
    }
}
