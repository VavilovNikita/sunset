package com.sunsetbeach.service;

import com.sunsetbeach.entity.AttendanceDeviceEntity;
import com.sunsetbeach.entity.NotificationSettingsEntity;
import com.sunsetbeach.entity.TerminalSilenceEpisodeEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.model.NotificationType;
import com.sunsetbeach.model.TodayShiftState;
import com.sunsetbeach.model.TodayShiftStatus;
import com.sunsetbeach.notification.NotificationMessages;
import com.sunsetbeach.entity.AttendancePunchEntity;
import com.sunsetbeach.entity.NotificationEntity;
import com.sunsetbeach.repository.AttendanceDeviceRepository;
import com.sunsetbeach.repository.NotificationRepository;
import com.sunsetbeach.repository.RosterEntryRepository;
import com.sunsetbeach.repository.ShiftCodeRepository;
import com.sunsetbeach.repository.TerminalSilenceEpisodeRepository;
import com.sunsetbeach.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The once-a-minute scanner behind the late / absence / terminal / block-reminder notifications -
 * the project's usual {@code @Scheduled} fixed-delay sweep. It holds no state of its own: every
 * condition is re-derived from the data each pass and an alert is raised through
 * {@link NotificationService#raise} under a {@code dedupKey} the database makes unique, so a repeated
 * (or racing) pass cannot duplicate anything, and a backend that was down catches up on its own.
 *
 * <p><b>Who is late is not decided here.</b> {@link AttendanceService#getTodayShiftBoard} is the one
 * definition ({@code LATE}: the interval has started, no complete punch pair covers it yet, and it
 * has not ended; {@code MISSED}: it has ended). This class only adds the configured thresholds on top
 * of the interval's planned start.
 *
 * <p><b>A silent terminal suppresses the roster alerts.</b> A terminal that has not been reached for
 * {@code terminalSilenceMinutes} cannot have reported anyone's punch, so "late" would be a false
 * accusation. While any active terminal is silent - or when there is no active terminal at all -
 * nothing about lateness or absence is raised; the directors get one "not responding" per episode and
 * one "back online" when it ends. This is the guard the attendance module already needed (see
 * {@code AttendanceDevicePollService}'s own javadoc on silence), now with a voice.
 */
@Service
public class NotificationScanService {

    private static final Logger log = LoggerFactory.getLogger(NotificationScanService.class);

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");
    private static final String ATTENDANCE_PATH = "/admin/roster?tab=today";
    private static final String MY_SCHEDULE_PATH = "/admin/schedule";
    /** How long after a late or absence message its correction is still looked for: a terminal that was down overnight included. */
    private static final int CORRECTION_DAYS = 2;
    private static final String DEVICES_PATH = "/admin/attendance-devices";

    private final NotificationSettingsService settingsService;
    private final NotificationService notificationService;
    private final BlockNotificationService blockNotificationService;
    private final StaffBotScanService staffBotScanService;
    private final AttendanceService attendanceService;
    private final AttendanceDeviceRepository deviceRepository;
    private final TerminalSilenceEpisodeRepository episodeRepository;
    private final UserRepository userRepository;
    private final AttendanceWorkDays workDays;
    private final RosterEntryRepository rosterEntryRepository;
    private final ShiftCodeRepository shiftCodeRepository;
    private final NotificationRepository notificationRepository;
    private final Clock clock;
    private final TransactionTemplate tx;

    public NotificationScanService(
            NotificationSettingsService settingsService,
            NotificationService notificationService,
            BlockNotificationService blockNotificationService,
            StaffBotScanService staffBotScanService,
            AttendanceService attendanceService,
            AttendanceDeviceRepository deviceRepository,
            TerminalSilenceEpisodeRepository episodeRepository,
            UserRepository userRepository,
            AttendanceWorkDays workDays,
            RosterEntryRepository rosterEntryRepository,
            ShiftCodeRepository shiftCodeRepository,
            NotificationRepository notificationRepository,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.settingsService = settingsService;
        this.notificationService = notificationService;
        this.blockNotificationService = blockNotificationService;
        this.staffBotScanService = staffBotScanService;
        this.attendanceService = attendanceService;
        this.deviceRepository = deviceRepository;
        this.episodeRepository = episodeRepository;
        this.userRepository = userRepository;
        this.workDays = workDays;
        this.rosterEntryRepository = rosterEntryRepository;
        this.shiftCodeRepository = shiftCodeRepository;
        this.notificationRepository = notificationRepository;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.notifications.scan-interval-ms:60000}", initialDelayString = "${app.notifications.initial-delay-ms:10000}")
    public void scan() {
        try {
            runOnce();
        } catch (RuntimeException e) {
            log.error("Notification scan failed", e);
        }
    }

    /** One pass. The three parts are independent: one failing doesn't skip the others. */
    public void runOnce() {
        NotificationSettingsEntity settings = settingsService.getEntity();
        boolean terminalsHealthy = false;
        try {
            terminalsHealthy = scanTerminals(settings);
        } catch (RuntimeException e) {
            log.error("Terminal health scan failed", e);
        }
        if (terminalsHealthy) {
            try {
                scanRoster(settings);
            } catch (RuntimeException e) {
                log.error("Late/absence scan failed", e);
            }
        }
        try {
            blockNotificationService.sendMorningReminders();
        } catch (RuntimeException e) {
            log.error("Block reminder scan failed", e);
        }
        // Shift requests, evening reminders, roster-change messages: independent of the terminal guard above.
        staffBotScanService.runOnce();
    }

    // ---- terminals ----------------------------------------------------------------------------

    /**
     * Raises "not responding" / "back online" and returns whether late/absence alerts may be raised:
     * true only when there is at least one active terminal and none of them is silent.
     */
    boolean scanTerminals(NotificationSettingsEntity settings) {
        LocalDateTime nowUtc = TimestampFormat.nowUtc(clock);
        Duration threshold = Duration.ofMinutes(settings.getTerminalSilenceMinutes());
        List<AttendanceDeviceEntity> devices = deviceRepository.findByActiveTrue();
        boolean anySilent = false;
        for (AttendanceDeviceEntity device : devices) {
            boolean silent = TerminalHealthService.isSilent(device, nowUtc, threshold);
            anySilent |= silent;
            if (!settings.isTerminalAlertsEnabled()) {
                continue;
            }
            try {
                if (silent) {
                    openEpisode(device, settings, nowUtc);
                } else {
                    closeEpisode(device, settings);
                }
            } catch (RuntimeException e) {
                log.error("Terminal alert for {} failed", device.getId(), e);
            }
        }
        // An episode of a terminal that was switched off is not "back online" - it is just gone.
        if (settings.isTerminalAlertsEnabled()) {
            List<String> activeIds = devices.stream().map(AttendanceDeviceEntity::getId).toList();
            tx.executeWithoutResult(status -> {
                for (TerminalSilenceEpisodeEntity episode : episodeRepository.findAll()) {
                    if (!activeIds.contains(episode.getDeviceId())) {
                        episodeRepository.delete(episode);
                    }
                }
            });
        }
        return !devices.isEmpty() && !anySilent;
    }

    private void openEpisode(AttendanceDeviceEntity device, NotificationSettingsEntity settings, LocalDateTime nowUtc) {
        LocalDateTime anchor = device.getLastSeenAt() != null ? device.getLastSeenAt() : device.getCreatedAt();
        tx.executeWithoutResult(status -> {
            // Only the pass that opens the episode raises it; the dedup key (device + when it went silent) is the backstop.
            if (episodeRepository.openIfAbsent(device.getId(), anchor, nowUtc) == 0) {
                return;
            }
            notificationService.raise(
                    NotificationType.TERMINAL_OFFLINE,
                    NotificationMessages.Key.TERMINAL_OFFLINE,
                    Arrays.asList(settings.getDirectorUserIds()),
                    Map.of("device", device.getName(), "time", hotelTime(anchor), NotificationService.PATH, DEVICES_PATH),
                    "TERMINAL_OFFLINE:" + device.getId() + ":" + epoch(anchor));
        });
    }

    private void closeEpisode(AttendanceDeviceEntity device, NotificationSettingsEntity settings) {
        tx.executeWithoutResult(status -> {
            TerminalSilenceEpisodeEntity episode = episodeRepository.findById(device.getId()).orElse(null);
            if (episode == null || episodeRepository.close(device.getId()) == 0) {
                return;
            }
            notificationService.raise(
                    NotificationType.TERMINAL_ONLINE,
                    NotificationMessages.Key.TERMINAL_ONLINE,
                    Arrays.asList(settings.getDirectorUserIds()),
                    Map.of("device", device.getName(), NotificationService.PATH, DEVICES_PATH),
                    "TERMINAL_ONLINE:" + device.getId() + ":" + epoch(episode.getAnchorLastSeenAt()));
        });
    }

    private static long epoch(LocalDateTime utc) {
        return utc == null ? 0 : utc.toEpochSecond(ZoneOffset.UTC);
    }

    private String hotelTime(LocalDateTime utc) {
        return utc == null ? "" : TimestampFormat.inHotelZone(utc, clock).format(HHMM);
    }

    // ---- late / absent --------------------------------------------------------------------------

    void scanRoster(NotificationSettingsEntity settings) {
        if (!settings.isLateEnabled() && !settings.isAbsenceEnabled()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<TodayShiftStatus> board = attendanceService.getTodayShiftBoard();
        try {
            scanArrivals(settings);
        } catch (RuntimeException e) {
            log.error("Arrival-after-absence scan failed", e);
        }
        for (TodayShiftStatus status : board) {
            // Someone punching with no plan has no start time to be late for.
            if (Boolean.TRUE.equals(status.getUnscheduled()) || !status.getReferenceTime().isPresent()) {
                continue;
            }
            if (status.getState() != TodayShiftState.LATE && status.getState() != TodayShiftState.MISSED) {
                continue;
            }
            // Without a PIN on the terminal no scan of theirs can be recognised, so "late" says nothing about them.
            if (Boolean.TRUE.equals(status.getNoTerminalPin())) {
                continue;
            }
            LocalDateTime intervalStart = status.getReferenceTime().get().atZoneSameInstant(clock.getZone()).toLocalDateTime();
            long minutes = Duration.between(intervalStart, now).toMinutes();
            int interval = intervalNumber(status, intervalStart.toLocalTime());
            String employeeId = status.getEmployeeUserId();
            // The day the shift began, not today: a night shift's alert must stay one alert after midnight.
            String key = employeeId + ":" + status.getDate() + ":" + interval;
            Map<String, String> params = Map.of(
                    "name", status.getEmployeeName(), "time", intervalStart.format(HHMM), NotificationService.PATH, ATTENDANCE_PATH);
            try {
                // LATE only while the interval is still running - a message "you are late" after it ended is noise (ABSENT covers that).
                if (settings.isLateEnabled() && status.getState() == TodayShiftState.LATE && minutes >= settings.getLateGraceMinutes()) {
                    raiseLate(settings, employeeId, params, key);
                }
                if (settings.isAbsenceEnabled() && minutes >= settings.getAbsenceMinutes()) {
                    List<String> directors = new ArrayList<>(Arrays.asList(settings.getDirectorUserIds()));
                    directors.remove(employeeId);
                    tx.executeWithoutResult(s -> notificationService.raise(
                            NotificationType.ABSENT, NotificationMessages.Key.ABSENT, directors, params, "ABSENT:" + key));
                }
            } catch (RuntimeException e) {
                log.error("Late/absence alert for {} failed", employeeId, e);
            }
        }
    }

    /**
     * Someone reported late or absent whose clock-in is known by now: the people who were told get one correction.
     * It starts from the messages that were sent, not from the Today board - a night or an evening shift has left the
     * board before its late punches arrive.
     *
     * <p>After an absence message: "arrived at HH:mm (N min late)", or that the message was a mistake when the scan
     * was within the grace time. An absence in the first half of a split shift followed by a clock-in for the second
     * says so. After a "late" message only a mistake is corrected (the person included): somebody who really was late
     * needs no second message. The arrival is the shared presence rule, and the dedup key keeps a repeated pass silent.
     */
    private void scanArrivals(NotificationSettingsEntity settings) {
        LocalDateTime now = LocalDateTime.now(clock);
        Map<String, List<NotificationEntity>> byInterval = notificationRepository
                .findByTypeInAndCreatedAtGreaterThanEqual(
                        List.of(NotificationType.ABSENT.getValue(), NotificationType.LATE.getValue()), TimestampFormat.nowUtc(clock).minusDays(CORRECTION_DAYS))
                .stream()
                .filter(n -> n.getDedupKey().startsWith("ABSENT:") || n.getDedupKey().startsWith("LATE:"))
                .collect(Collectors.groupingBy(n -> n.getDedupKey().substring(n.getDedupKey().indexOf(':') + 1)));
        for (var told : byInterval.entrySet()) {
            try {
                correct(told.getKey(), told.getValue(), byInterval, settings, now);
            } catch (RuntimeException e) {
                log.error("Arrival message for {} failed", told.getKey(), e);
            }
        }
    }

    /** @param key {@code employee:day:interval}, as in the dedup keys */
    private void correct(
            String key, List<NotificationEntity> told, Map<String, List<NotificationEntity>> all, NotificationSettingsEntity settings, LocalDateTime now) {
        String[] parts = key.split(":");
        String employeeId = parts[0];
        LocalDate day = LocalDate.parse(parts[1]);
        int interval = Integer.parseInt(parts[2]);
        UserEntity employee = userRepository.findById(employeeId).filter(UserEntity::isActive).orElse(null);
        var entry = rosterEntryRepository.findByEmployeeUserIdAndDate(employeeId, day).orElse(null);
        if (employee == null || entry == null) {
            return;
        }
        List<ShiftTimes.Interval> planned = ShiftTimes.on(day, shiftCodeRepository.findById(entry.getShiftCodeId()).orElse(null));
        if (planned.size() < interval) {
            return;
        }
        List<AttendancePunchEntity> punches = workDays.forEmployee(employeeId, day, day).getOrDefault(day, List.of());
        ShiftTimes.Interval shift = planned.get(interval - 1);
        var arrival = AttendancePunchPairing.presenceIn(punches, shift.start(), shift.end(), now);
        List<String> toldAbsent = recipients(told, "ABSENT:");
        if (arrival.isEmpty()) {
            if (interval == 1 && planned.size() == 2 && !all.containsKey(employeeId + ":" + day + ":2")) {
                AttendancePunchPairing.presenceIn(punches, planned.get(1).start(), planned.get(1).end(), now).ifPresent(second -> raiseArrival(
                        NotificationType.ABSENT, NotificationMessages.Key.ARRIVED_SECOND_HALF, toldAbsent, employee, second.arrivedAt(), 0, ATTENDANCE_PATH, key));
            }
            return;
        }
        LocalDateTime at = arrival.get().arrivedAt();
        long minutesLate = Math.max(0, Duration.between(shift.start(), at).toMinutes());
        boolean mistake = minutesLate < Math.max(1, settings.getLateGraceMinutes());
        raiseArrival(
                NotificationType.ABSENT, mistake ? NotificationMessages.Key.ARRIVED_ON_TIME : NotificationMessages.Key.ARRIVED_AFTER_ABSENT,
                toldAbsent, employee, at, minutesLate, ATTENDANCE_PATH, key);
        if (mistake) {
            List<String> toldLate = recipients(told, "LATE:");
            if (toldLate.remove(employeeId)) {
                raiseArrival(
                        NotificationType.LATE, NotificationMessages.Key.ARRIVED_ON_TIME_SELF, List.of(employeeId), employee, at, minutesLate, MY_SCHEDULE_PATH, key);
            }
            raiseArrival(NotificationType.LATE, NotificationMessages.Key.ARRIVED_ON_TIME, toldLate, employee, at, minutesLate, ATTENDANCE_PATH, key);
        }
    }

    /** One key for everybody told about this interval: whoever got both messages hears the correction once. */
    private void raiseArrival(
            NotificationType type, NotificationMessages.Key message, List<String> recipients, UserEntity employee, LocalDateTime at, long minutesLate,
            String path, String key) {
        Map<String, String> params = Map.of(
                "name", employee.getName(), "time", at.format(HHMM), "minutes", String.valueOf(minutesLate), NotificationService.PATH, path);
        tx.executeWithoutResult(s -> notificationService.raise(type, message, recipients, params, "ARRIVED:" + key));
    }

    private static List<String> recipients(List<NotificationEntity> told, String kind) {
        return told.stream()
                .filter(n -> n.getDedupKey().startsWith(kind))
                .map(NotificationEntity::getRecipientUserId)
                .distinct()
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private void raiseLate(NotificationSettingsEntity settings, String employeeId, Map<String, String> params, String key) {
        UserEntity employee = userRepository.findById(employeeId).orElse(null);
        if (employee == null || !employee.isActive()) {
            return;
        }
        List<String> others = new ArrayList<>(Arrays.asList(settings.getLateRecipientUserIds()));
        others.remove(employeeId);
        Map<String, String> own = new HashMap<>(params);
        own.put(NotificationService.PATH, MY_SCHEDULE_PATH);
        tx.executeWithoutResult(s -> {
            // One dedup key, two wordings: the person is told "you are late", the others "X is late".
            notificationService.raise(NotificationType.LATE, NotificationMessages.Key.LATE_SELF, List.of(employeeId), own, "LATE:" + key);
            notificationService.raise(NotificationType.LATE, NotificationMessages.Key.LATE_STAFF, others, params, "LATE:" + key);
        });
    }

    /** 1 or 2: which of the shift code's intervals this start time belongs to. */
    private static int intervalNumber(TodayShiftStatus status, LocalTime start) {
        var code = status.getShiftCode();
        if (code != null && code.getStartTime2().isPresent() && LocalTime.parse(code.getStartTime2().get()).equals(start)) {
            return 2;
        }
        return 1;
    }
}
