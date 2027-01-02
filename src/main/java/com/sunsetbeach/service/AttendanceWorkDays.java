package com.sunsetbeach.service;

import com.sunsetbeach.entity.AttendancePunchEntity;
import com.sunsetbeach.entity.RosterEntryEntity;
import com.sunsetbeach.entity.ShiftCodeEntity;
import com.sunsetbeach.repository.AttendancePunchRepository;
import com.sunsetbeach.repository.RosterEntryRepository;
import com.sunsetbeach.repository.ShiftCodeRepository;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Which work day a punch belongs to - the one answer ({@link #assign}) behind the scanner's IN/OUT, the month summary,
 * the Today board, the notification scan, the exports, a day's correction and its history. A punch belongs to its own
 * calendar day, except a clock-out after midnight, which closes the evening it began on. Nothing stored is rewritten:
 * it is worked out on reading, so a changed roster is enough to put a night right.
 *
 * <p>The rule, for a punch on day D ("yesterday" is D-1), anchored on the roster:
 * <ol>
 *   <li>A punch an administrator's correction put on a day ({@code workDate}) stays there.
 *   <li>Yesterday's rostered shift crosses midnight: every punch until its end is yesterday's (arriving at 00:30 for a
 *       22:00 shift included). After its end, a punch still closes yesterday while yesterday has an open IN, until
 *       {@link #nightClosesUntil}; and for {@link #MISSED_CLOCK_IN} after the end whatever it holds - a lone clock-out, or an extra scan, then
 *       flags that one night instead of turning every later evening's IN into an OUT. A scan within
 *       {@link #REPEATED_SCAN} of the one that closed the night is the night's too.
 *   <li>Otherwise, before {@link #EARLY_HOURS_UNTIL}, a punch closes yesterday if yesterday has an open IN and the
 *       employee's own shift of D is not about to start ({@link #OWN_SHIFT_MARGIN}), or repeats the punch after midnight that closed it: a bar evening that ends at 00:30,
 *       but not the morning arrival of someone who forgot to clock out the evening before.
 * </ol>
 * Known limits: with no shift planned for D, a forgotten clock-out followed by an arrival before 06:00 is read as the
 * clock-out; and a shift that starts at 00:00 is not reached by a clock-in just before midnight.
 */
@Component
public class AttendanceWorkDays {

    /** Before this hour an unpaired evening can still be closed by somebody whose shift does not cross midnight. */
    static final LocalTime EARLY_HOURS_UNTIL = LocalTime.of(6, 0);
    /** From this long before a shift starts, a punch is an arrival for it and not a late clock-out. */
    static final Duration OWN_SHIFT_MARGIN = Duration.ofMinutes(60);
    /** How long after a night shift's planned end its clock-out may still come. */
    static final Duration NIGHT_OVERTIME = Duration.ofHours(8);
    /** How long after a night shift's planned end a lone punch is that night's clock-out although nobody clocked in. */
    static final Duration MISSED_CLOCK_IN = Duration.ofHours(2);
    /** A scan this soon after the one that closed a night is a repeat of it, however late the night ran. */
    static final Duration REPEATED_SCAN = Duration.ofHours(1);
    /**
     * Whether an evening is open depends on the evening before it when the roster says nothing, so a reading starts this
     * many days early: past a weekly day off, where the chain begins afresh.
     */
    private static final int LOOKBACK_DAYS = 10;

    private final AttendancePunchRepository punchRepository;
    private final RosterEntryRepository entryRepository;
    private final ShiftCodeRepository shiftCodeRepository;

    public AttendanceWorkDays(AttendancePunchRepository punchRepository, RosterEntryRepository entryRepository, ShiftCodeRepository shiftCodeRepository) {
        this.punchRepository = punchRepository;
        this.entryRepository = entryRepository;
        this.shiftCodeRepository = shiftCodeRepository;
    }

    /** One employee's live punches of the work days {@code from..to}, oldest first within a day; days without any are absent. */
    public NavigableMap<LocalDate, List<AttendancePunchEntity>> forEmployee(String employeeUserId, LocalDate from, LocalDate to) {
        return within(assign(livePunches(employeeUserId, from, to), codesOf(employeeUserId, from, to)), from, to);
    }

    /** The same for everybody who has a live punch on those work days, by employee id. */
    public Map<String, NavigableMap<LocalDate, List<AttendancePunchEntity>>> forEveryone(LocalDate from, LocalDate to) {
        Map<String, List<AttendancePunchEntity>> punches = punchRepository
                .findByPunchAtBetweenAndVoidedAtIsNullOrderByEmployeeUserIdAscPunchAtAsc(windowStart(from), windowEnd(to)).stream()
                .collect(Collectors.groupingBy(AttendancePunchEntity::getEmployeeUserId));
        Map<String, List<RosterEntryEntity>> entries = entryRepository.findByDateBetween(from.minusDays(LOOKBACK_DAYS), to.plusDays(1)).stream()
                .collect(Collectors.groupingBy(RosterEntryEntity::getEmployeeUserId));
        Map<String, ShiftCodeEntity> codes = codesById(entries.values().stream().flatMap(List::stream).toList());
        Map<String, NavigableMap<LocalDate, List<AttendancePunchEntity>>> result = new HashMap<>();
        punches.forEach((employeeId, own) -> {
            var days = within(assign(own, byDate(entries.getOrDefault(employeeId, List.of()), codes)), from, to);
            if (!days.isEmpty()) result.put(employeeId, days);
        });
        return result;
    }

    /** Where a punch at {@code at} falls: its work day and that day's live punches before and after it. */
    record Placement(LocalDate day, int earlier, int later) {
    }

    /** The place a punch that is not stored yet would take - what decides the IN/OUT of a scan. */
    Placement placementOf(String employeeUserId, LocalDateTime at) {
        LocalDate date = at.toLocalDate();
        AttendancePunchEntity candidate = new AttendancePunchEntity();
        candidate.setPunchAt(at);
        List<AttendancePunchEntity> punches = new ArrayList<>(livePunches(employeeUserId, date.minusDays(1), date));
        punches.add(candidate);
        punches.sort(Comparator.comparing(AttendancePunchEntity::getPunchAt)); // stable: a punch already at this very moment stays first
        for (var day : assign(punches, codesOf(employeeUserId, date.minusDays(1), date)).entrySet()) {
            int index = day.getValue().indexOf(candidate);
            if (index >= 0) return new Placement(day.getKey(), index, day.getValue().size() - index - 1);
        }
        throw new IllegalStateException("The punch was put on no day");
    }

    /** {@code punches}: one employee's live punches, oldest first. {@code codes}: the shift code of each rostered day. See this class's own javadoc. */
    static NavigableMap<LocalDate, List<AttendancePunchEntity>> assign(List<AttendancePunchEntity> punches, Map<LocalDate, ShiftCodeEntity> codes) {
        NavigableMap<LocalDate, List<AttendancePunchEntity>> days = new TreeMap<>();
        for (AttendancePunchEntity punch : punches) {
            LocalDate day = punch.getWorkDate();
            if (day == null) {
                LocalDate own = punch.getPunchAt().toLocalDate();
                day = closesYesterday(punch.getPunchAt(), days.getOrDefault(own.minusDays(1), List.of()), codes) ? own.minusDays(1) : own;
            }
            days.computeIfAbsent(day, d -> new ArrayList<>()).add(punch);
        }
        return days;
    }

    private static boolean closesYesterday(LocalDateTime at, List<AttendancePunchEntity> yesterday, Map<LocalDate, ShiftCodeEntity> codes) {
        LocalDate today = at.toLocalDate();
        boolean open = yesterday.size() % 2 == 1;
        ShiftCodeEntity night = codes.get(today.minusDays(1));
        if (ShiftTimes.crossesMidnight(night)) {
            LocalDateTime end = nightEnd(today.minusDays(1), night);
            if (at.isBefore(end)) {
                // A night an administrator has already written down in full takes nothing more.
                return open || !corrected(yesterday);
            }
            return at.isBefore(nightClosesUntil(today.minusDays(1), night, codes.get(today)))
                    && (open || repeatsTheLast(at, yesterday) || (!corrected(yesterday) && !at.isAfter(end.plus(MISSED_CLOCK_IN))));
        }
        return (open || (repeatsTheLast(at, yesterday) && !yesterday.get(yesterday.size() - 1).getPunchAt().isBefore(today.atStartOfDay())))
                && at.toLocalTime().isBefore(EARLY_HOURS_UNTIL) && !ownShiftIsDue(at, codes.get(today));
    }

    /** A second scan soon after the one that closed the night is that night's too, not the next evening's arrival. */
    private static boolean repeatsTheLast(LocalDateTime at, List<AttendancePunchEntity> yesterday) {
        return !yesterday.isEmpty() && !corrected(yesterday)
                && !at.isAfter(yesterday.get(yesterday.size() - 1).getPunchAt().plus(REPEATED_SCAN));
    }

    private static boolean corrected(List<AttendancePunchEntity> day) {
        return day.stream().anyMatch(p -> p.getWorkDate() != null);
    }

    private static boolean ownShiftIsDue(LocalDateTime at, ShiftCodeEntity code) {
        List<ShiftTimes.Interval> own = ShiftTimes.on(at.toLocalDate(), code);
        return !own.isEmpty() && !at.isBefore(own.get(0).start().minus(OWN_SHIFT_MARGIN));
    }

    private static LocalDateTime nightEnd(LocalDate day, ShiftCodeEntity night) {
        List<ShiftTimes.Interval> intervals = ShiftTimes.on(day, night);
        return intervals.get(intervals.size() - 1).end();
    }

    /**
     * Until when a clock-out still belongs to the night shift that began on {@code day}: {@link #NIGHT_OVERTIME} after its
     * planned end, but never past the middle of the gap before the employee's own next shift - from there on it is an arrival.
     */
    static LocalDateTime nightClosesUntil(LocalDate day, ShiftCodeEntity night, ShiftCodeEntity nextDayCode) {
        LocalDateTime end = nightEnd(day, night);
        LocalDateTime limit = end.plus(NIGHT_OVERTIME);
        List<ShiftTimes.Interval> next = ShiftTimes.on(day.plusDays(1), nextDayCode);
        if (next.isEmpty()) return limit;
        LocalDateTime start = next.get(0).start();
        if (!start.isAfter(end)) return end;
        LocalDateTime middle = end.plus(Duration.between(end, start).dividedBy(2));
        return middle.isBefore(limit) ? middle : limit;
    }

    /**
     * Whether the work day {@code day} is behind us: no clock-in or clock-out on it is still to come. Only such a day can
     * be missed or lack a clock-out. {@code open}: the day has an unpaired IN.
     */
    static boolean isOver(LocalDate day, ShiftCodeEntity code, ShiftCodeEntity nextDayCode, boolean open, LocalDateTime now) {
        if (!day.isBefore(now.toLocalDate())) return false;
        if (ShiftTimes.crossesMidnight(code)) {
            return !now.isBefore(open ? nightClosesUntil(day, code, nextDayCode) : nightEnd(day, code));
        }
        boolean mayStillClose = open && day.equals(now.toLocalDate().minusDays(1)) && now.toLocalTime().isBefore(EARLY_HOURS_UNTIL)
                && !ownShiftIsDue(now, nextDayCode);
        return !mayStillClose;
    }

    private List<AttendancePunchEntity> livePunches(String employeeUserId, LocalDate from, LocalDate to) {
        return punchRepository.findByEmployeeUserIdAndPunchAtBetweenAndVoidedAtIsNullOrderByPunchAt(employeeUserId, windowStart(from), windowEnd(to));
    }

    private Map<LocalDate, ShiftCodeEntity> codesOf(String employeeUserId, LocalDate from, LocalDate to) {
        List<RosterEntryEntity> entries = entryRepository.findByEmployeeUserIdAndDateBetween(employeeUserId, from.minusDays(LOOKBACK_DAYS), to.plusDays(1));
        return byDate(entries, codesById(entries));
    }

    private Map<String, ShiftCodeEntity> codesById(List<RosterEntryEntity> entries) {
        return shiftCodeRepository.findAllById(entries.stream().map(RosterEntryEntity::getShiftCodeId).distinct().toList()).stream()
                .collect(Collectors.toMap(ShiftCodeEntity::getId, c -> c));
    }

    private static Map<LocalDate, ShiftCodeEntity> byDate(List<RosterEntryEntity> entries, Map<String, ShiftCodeEntity> codes) {
        Map<LocalDate, ShiftCodeEntity> byDate = new HashMap<>();
        entries.forEach(e -> byDate.put(e.getDate(), codes.get(e.getShiftCodeId())));
        return byDate;
    }

    private static NavigableMap<LocalDate, List<AttendancePunchEntity>> within(
            NavigableMap<LocalDate, List<AttendancePunchEntity>> days, LocalDate from, LocalDate to) {
        return new TreeMap<>(days.subMap(from, true, to, true));
    }

    private static LocalDateTime windowStart(LocalDate from) {
        return from.minusDays(LOOKBACK_DAYS).atStartOfDay();
    }

    /** The morning after the last day, where its clock-out may be. */
    private static LocalDateTime windowEnd(LocalDate to) {
        return to.plusDays(2).atStartOfDay();
    }
}
