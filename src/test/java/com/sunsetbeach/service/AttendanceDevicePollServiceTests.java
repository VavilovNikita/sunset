package com.sunsetbeach.service;
import com.sunsetbeach.AbstractIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.attendance.AttendanceDeviceException;
import com.sunsetbeach.attendance.FakeZkTerminalClient;
import com.sunsetbeach.attendance.RawAttendancePunch;
import com.sunsetbeach.attendance.ZkTerminalClient;
import com.sunsetbeach.entity.AttendanceDeviceEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.model.PunchDirection;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.repository.AttendanceDeviceRepository;
import com.sunsetbeach.repository.AttendancePunchRepository;
import com.sunsetbeach.repository.UserRepository;
import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.time.LocalTime;
import com.sunsetbeach.model.PunchSource;
import com.sunsetbeach.entity.AttendancePunchEntity;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * {@code AttendanceDevicePollService}'s own orchestration - {@code lastSeenAt}, per-device
 * independence (one device failing must not stop another from being polled), and unattributable
 * punches being skipped rather than crashing the poll - built and tested entirely against {@link
 * FakeZkTerminalClient} (see {@code ZkTerminalClient}'s own javadoc), swapped in for the real
 * bean the same way {@code SpaMapServiceTests} swaps in a fixed {@code Clock}: a {@code @Primary}
 * bean in a nested {@code @TestConfiguration}.
 */
@SpringBootTest
class AttendanceDevicePollServiceTests extends AbstractIntegrationTest {

    @TestConfiguration
    static class FakeClientConfig {
        @Bean
        @Primary
        FakeZkTerminalClient fakeZkTerminalClient() {
            return new FakeZkTerminalClient();
        }
    }

    @Autowired
    private AttendanceDevicePollService attendanceDevicePollService;

    @Autowired
    private ZkTerminalClient zkTerminalClient;

    @Autowired
    private AttendanceDeviceRepository attendanceDeviceRepository;

    @Autowired
    private AttendancePunchRepository attendancePunchRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<String> createdDeviceIds = new ArrayList<>();
    private final List<String> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        attendancePunchRepository.deleteAll(attendancePunchRepository.findAll().stream().filter(p -> createdUserIds.contains(p.getEmployeeUserId())).toList());
        createdUserIds.forEach(userRepository::deleteById);
        attendanceDeviceRepository.deleteAllById(createdDeviceIds);
    }

    private FakeZkTerminalClient fake() {
        return (FakeZkTerminalClient) zkTerminalClient;
    }

    private AttendanceDeviceEntity createDevice() {
        AttendanceDeviceEntity device = new AttendanceDeviceEntity();
        device.setName("Poll Test Terminal " + UUID.randomUUID());
        device.setSerial("SN-" + UUID.randomUUID());
        device.setAddress("127.0.0.1");
        device.setTimezone("Asia/Bangkok");
        AttendanceDeviceEntity saved = attendanceDeviceRepository.saveAndFlush(device);
        createdDeviceIds.add(saved.getId());
        return saved;
    }

    private UserEntity createEnrolledUser(int enrollmentNumber) {
        UserEntity user = new UserEntity();
        user.setName("Poll Test Employee " + UUID.randomUUID());
        user.setRole(Role.WAITER);
        user.setActive(true);
        user.setEnrollmentNumber(enrollmentNumber);
        UserEntity saved = userRepository.saveAndFlush(user);
        createdUserIds.add(saved.getId());
        return saved;
    }

    private static int uniqueEnrollmentNumber() {
        return Math.abs(UUID.randomUUID().hashCode()) % 1_000_000 + 1;
    }

    @Test
    void pollDevices_successfulPoll_setsLastSeenAtAndIngestsPunches() {
        AttendanceDeviceEntity device = createDevice();
        int enrollmentNumber = uniqueEnrollmentNumber();
        UserEntity employee = createEnrolledUser(enrollmentNumber);
        LocalDate date = LocalDate.of(2027, 9, 1);
        fake().queue(
                device.getId(),
                List.of(
                        new RawAttendancePunch(enrollmentNumber, date.atTime(9, 0), PunchDirection.IN),
                        new RawAttendancePunch(enrollmentNumber, date.atTime(18, 0), PunchDirection.OUT)));

        attendanceDevicePollService.pollDevices();

        AttendanceDeviceEntity reloaded = attendanceDeviceRepository.findById(device.getId()).orElseThrow();
        assertThat(reloaded.getLastSeenAt()).isNotNull();
        assertThat(attendancePunchRepository
                        .findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(employee.getId(), date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .hasSize(2);
    }

    /** The absence scan runs beside the poll and trusts a terminal from the moment it is marked seen. */
    @Test
    void pollDevices_marksTheDeviceSeenOnlyAfterItsPunchesAreStored() {
        AttendanceDeviceEntity device = createDevice();
        int enrollmentNumber = uniqueEnrollmentNumber();
        createEnrolledUser(enrollmentNumber);
        List<LocalDateTime> seenWhileStoring = new ArrayList<>();
        // A trigger looks at the device's row at the very moment the punch is inserted.
        jdbc.execute("CREATE TABLE seen_probe (seen timestamp)");
        jdbc.execute("CREATE FUNCTION seen_probe() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN "
                + "INSERT INTO seen_probe SELECT \"lastSeenAt\" FROM \"AttendanceDevice\" WHERE id = NEW.\"deviceId\"; RETURN NEW; END $$");
        jdbc.execute("CREATE TRIGGER seen_probe BEFORE INSERT ON \"AttendancePunch\" FOR EACH ROW EXECUTE FUNCTION seen_probe()");
        try {
            fake().queue(device.getId(), List.of(new RawAttendancePunch(enrollmentNumber, LocalDate.of(2027, 9, 1).atTime(9, 0), PunchDirection.IN)));
            attendanceDevicePollService.pollDevices();
            seenWhileStoring.addAll(jdbc.query("SELECT seen FROM seen_probe", (rs, i) -> rs.getObject(1, LocalDateTime.class)));
        } finally {
            jdbc.execute("DROP TRIGGER seen_probe ON \"AttendancePunch\"");
            jdbc.execute("DROP FUNCTION seen_probe()");
            jdbc.execute("DROP TABLE seen_probe");
        }

        assertThat(seenWhileStoring).hasSize(1).containsOnlyNulls();
        assertThat(attendanceDeviceRepository.findById(device.getId()).orElseThrow().getLastSeenAt()).isNotNull();
    }

    @Test
    void pollDevices_deviceUnreachable_leavesLastSeenAtUntouched() {
        AttendanceDeviceEntity device = createDevice();
        fake().queue(device.getId(), new AttendanceDeviceException("simulated: unreachable"));

        attendanceDevicePollService.pollDevices();

        AttendanceDeviceEntity reloaded = attendanceDeviceRepository.findById(device.getId()).orElseThrow();
        assertThat(reloaded.getLastSeenAt()).isNull();
    }

    /** The whole point of a per-device sweep: one bad terminal must not stop the others from being read. */
    @Test
    void pollDevices_oneDeviceFails_anotherStillPolledSuccessfully() {
        AttendanceDeviceEntity failing = createDevice();
        AttendanceDeviceEntity working = createDevice();
        int enrollmentNumber = uniqueEnrollmentNumber();
        UserEntity employee = createEnrolledUser(enrollmentNumber);
        LocalDate date = LocalDate.of(2027, 9, 2);
        fake().queue(failing.getId(), new AttendanceDeviceException("simulated: unreachable"));
        fake().queue(working.getId(), List.of(new RawAttendancePunch(enrollmentNumber, date.atTime(9, 0), PunchDirection.IN)));

        attendanceDevicePollService.pollDevices();

        assertThat(attendanceDeviceRepository.findById(failing.getId()).orElseThrow().getLastSeenAt()).isNull();
        assertThat(attendanceDeviceRepository.findById(working.getId()).orElseThrow().getLastSeenAt()).isNotNull();
        assertThat(attendancePunchRepository
                        .findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(employee.getId(), date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .hasSize(1);
    }

    /** An unattributable punch (no matching enrollment number) is skipped, not a reason to fail the whole poll. */
    @Test
    void pollDevices_unknownEnrollmentNumber_isSkippedNotFatal() {
        AttendanceDeviceEntity device = createDevice();
        int knownNumber = uniqueEnrollmentNumber();
        int unknownNumber = uniqueEnrollmentNumber();
        UserEntity employee = createEnrolledUser(knownNumber);
        LocalDate date = LocalDate.of(2027, 9, 3);
        fake().queue(
                device.getId(),
                List.of(
                        new RawAttendancePunch(unknownNumber, date.atTime(8, 0), PunchDirection.IN),
                        new RawAttendancePunch(knownNumber, date.atTime(9, 0), PunchDirection.IN)));

        attendanceDevicePollService.pollDevices();

        assertThat(attendanceDeviceRepository.findById(device.getId()).orElseThrow().getLastSeenAt()).isNotNull();
        assertThat(attendancePunchRepository
                        .findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(employee.getId(), date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .hasSize(1);
    }

    @Test
    void pollDevices_inactiveDevice_isNotPolledAtAll() {
        AttendanceDeviceEntity device = createDevice();
        device.setActive(false);
        attendanceDeviceRepository.saveAndFlush(device);
        int before = fake().pollCount();

        attendanceDevicePollService.pollDevices();

        assertThat(fake().pollCount()).isEqualTo(before);
    }

    /** Re-polling the same window again (a real re-send, or just the next cycle re-reading the whole log) must not duplicate rows. */
    @Test
    void pollDevices_samePunchAcrossTwoPollCycles_landsOnce() {
        AttendanceDeviceEntity device = createDevice();
        int enrollmentNumber = uniqueEnrollmentNumber();
        UserEntity employee = createEnrolledUser(enrollmentNumber);
        LocalDate date = LocalDate.of(2027, 9, 4);
        RawAttendancePunch punch = new RawAttendancePunch(enrollmentNumber, date.atTime(9, 0), PunchDirection.IN);
        fake().queue(device.getId(), List.of(punch));
        fake().queue(device.getId(), List.of(punch));

        attendanceDevicePollService.pollDevices();
        attendanceDevicePollService.pollDevices();

        assertThat(attendancePunchRepository
                        .findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(employee.getId(), date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .hasSize(1);
    }

    /** No watermark yet (never read before) - since=null is a full read, not a windowed one starting from nothing. */
    @Test
    void pollDevices_firstEverPoll_requestsFullReadNotWindowed() {
        AttendanceDeviceEntity device = createDevice();
        fake().queue(device.getId(), List.of());

        attendanceDevicePollService.pollDevices();

        assertThat(fake().lastSinceRequested(device.getId())).isNull();
    }

    /** Once a watermark exists, the next poll windows from it minus the overlap - not from scratch, and not exactly at it. */
    @Test
    void pollDevices_afterFirstPunchIngested_nextPollWindowsFromWatermarkMinusOverlap() {
        AttendanceDeviceEntity device = createDevice();
        int enrollmentNumber = uniqueEnrollmentNumber();
        createEnrolledUser(enrollmentNumber);
        LocalDateTime firstPunchAt = LocalDate.of(2027, 9, 5).atTime(9, 0);
        fake().queue(device.getId(), List.of(new RawAttendancePunch(enrollmentNumber, firstPunchAt, PunchDirection.IN)));
        fake().queue(device.getId(), List.of());

        attendanceDevicePollService.pollDevices();
        attendanceDevicePollService.pollDevices();

        assertThat(fake().lastSinceRequested(device.getId())).isEqualTo(firstPunchAt.minus(AttendanceDevicePollService.WATERMARK_OVERLAP));
    }

    /** A full read (the first poll, here) detects and persists the record layout size a later windowed read will rely on. */
    @Test
    void pollDevices_firstFullRead_persistsDetectedRecordSize() {
        AttendanceDeviceEntity device = createDevice();
        int enrollmentNumber = uniqueEnrollmentNumber();
        createEnrolledUser(enrollmentNumber);
        fake().queue(device.getId(), List.of(new RawAttendancePunch(enrollmentNumber, LocalDate.of(2027, 9, 6).atTime(9, 0), PunchDirection.IN)));

        attendanceDevicePollService.pollDevices();

        assertThat(attendanceDeviceRepository.findById(device.getId()).orElseThrow().getAttendanceRecordSize()).isNotNull();
    }

    /** The manual re-sync this feature keeps available: forces a full read even though a watermark already exists. */
    @Test
    void resyncNow_forcesFullReadEvenWithExistingWatermark() {
        AttendanceDeviceEntity device = createDevice();
        int enrollmentNumber = uniqueEnrollmentNumber();
        createEnrolledUser(enrollmentNumber);
        fake().queue(device.getId(), List.of(new RawAttendancePunch(enrollmentNumber, LocalDate.of(2027, 9, 7).atTime(9, 0), PunchDirection.IN)));
        fake().queue(device.getId(), List.of());

        attendanceDevicePollService.pollDevices();
        attendanceDevicePollService.resyncNow(device.getId());

        assertThat(fake().lastSinceRequested(device.getId())).isNull();
    }

    @Test
    void resyncNow_unknownDevice_throwsNotFound() {
        assertThatThrownBy(() -> attendanceDevicePollService.resyncNow("no-such-device-id")).isInstanceOf(NotFoundException.class);
    }

    /**
     * A device (or a windowed-read merge across a poll boundary) can hand back records slightly
     * out of chronological order. {@code pollOneDevice} sorts by {@code deviceTimestamp} before
     * ingesting so history-based direction parity (see {@code AttendanceService#ingestDevicePunch})
     * is computed correctly regardless - queuing the OUT punch ahead of the IN punch here proves
     * the sort runs, not just that the fake happens to hand records back in a convenient order.
     */
    @Test
    void pollDevices_punchesReturnedOutOfOrder_stillIngestedWithCorrectParity() {
        AttendanceDeviceEntity device = createDevice();
        int enrollmentNumber = uniqueEnrollmentNumber();
        UserEntity employee = createEnrolledUser(enrollmentNumber);
        LocalDate date = LocalDate.of(2027, 9, 14);
        LocalDateTime morning = date.atTime(9, 0);
        LocalDateTime evening = date.atTime(18, 0);
        // Deliberately queued out of chronological order.
        fake().queue(
                device.getId(),
                List.of(
                        new RawAttendancePunch(enrollmentNumber, evening, PunchDirection.IN),
                        new RawAttendancePunch(enrollmentNumber, morning, PunchDirection.IN)));

        attendanceDevicePollService.pollDevices();

        List<com.sunsetbeach.entity.AttendancePunchEntity> saved = attendancePunchRepository
                .findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(employee.getId(), date.atStartOfDay(), date.plusDays(1).atStartOfDay());
        assertThat(saved).hasSize(2);
        assertThat(saved.get(0).getPunchAt()).isEqualTo(morning);
        assertThat(saved.get(0).getDirection()).isEqualTo(PunchDirection.IN);
        assertThat(saved.get(1).getPunchAt()).isEqualTo(evening);
        assertThat(saved.get(1).getDirection()).isEqualTo(PunchDirection.OUT);
    }

    /**
     * The whole point of this change: a device whose firmware rejects the windowed command must
     * not fail silently into "reads the full log forever, nobody notices" - the poll service has
     * to persist that fact where a person can see it (see AttendanceDeviceEntity#
     * windowedReadUnsupported's own javadoc), set from what the fake terminal actually answered
     * on the poll that tested it, not a default.
     */
    @Test
    void pollDevices_windowedReadRejected_marksDeviceUnsupported() {
        AttendanceDeviceEntity device = createDevice();
        assertThat(device.isWindowedReadUnsupported()).isFalse();
        int enrollmentNumber = uniqueEnrollmentNumber();
        createEnrolledUser(enrollmentNumber);
        LocalDateTime firstPunchAt = LocalDate.of(2027, 9, 8).atTime(9, 0);
        // Poll 1: no watermark yet, a plain full read - establishes the watermark the next poll windows from.
        fake().queue(device.getId(), List.of(new RawAttendancePunch(enrollmentNumber, firstPunchAt, PunchDirection.IN)));
        // Poll 2: a watermark now exists, so this is windowed - and this fake terminal rejects it.
        fake().queue(device.getId(), new FakeZkTerminalClient.FakeOutcome(List.of(), true));

        attendanceDevicePollService.pollDevices();
        attendanceDevicePollService.pollDevices();

        assertThat(attendanceDeviceRepository.findById(device.getId()).orElseThrow().isWindowedReadUnsupported()).isTrue();
    }

    /** Firmware can be updated, or a replacement unit swapped in under the same row - a later poll succeeding with a window clears the flag. */
    @Test
    void pollDevices_windowedReadLaterSucceeds_clearsPreviouslySetFlag() {
        AttendanceDeviceEntity device = createDevice();
        int enrollmentNumber = uniqueEnrollmentNumber();
        createEnrolledUser(enrollmentNumber);
        LocalDateTime firstPunchAt = LocalDate.of(2027, 9, 9).atTime(9, 0);
        fake().queue(device.getId(), List.of(new RawAttendancePunch(enrollmentNumber, firstPunchAt, PunchDirection.IN)));
        fake().queue(device.getId(), new FakeZkTerminalClient.FakeOutcome(List.of(), true));
        fake().queue(device.getId(), new FakeZkTerminalClient.FakeOutcome(List.of(), false));

        attendanceDevicePollService.pollDevices();
        attendanceDevicePollService.pollDevices();
        assertThat(attendanceDeviceRepository.findById(device.getId()).orElseThrow().isWindowedReadUnsupported()).isTrue();

        attendanceDevicePollService.pollDevices();

        assertThat(attendanceDeviceRepository.findById(device.getId()).orElseThrow().isWindowedReadUnsupported()).isFalse();
    }

    private static RawAttendancePunch scan(int enrollmentNumber, LocalDate date, String time) {
        return new RawAttendancePunch(enrollmentNumber, date.atTime(LocalTime.parse(time)), PunchDirection.IN);
    }

    private List<String> live(UserEntity employee, LocalDate date) {
        return attendancePunchRepository
                .findByEmployeeUserIdAndPunchAtBetweenAndVoidedAtIsNullOrderByPunchAt(employee.getId(), date.atStartOfDay(), date.plusDays(1).atStartOfDay())
                .stream()
                .map(p -> p.getDirection() + " " + p.getPunchAt().toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm:ss")))
                .toList();
    }

    /** The whole log is read again on every poll (the terminal has no windowed read), growing scan by scan over the day. */
    private void pollGrowingLog(AttendanceDeviceEntity device, int enrollmentNumber, LocalDate date, String... times) {
        List<RawAttendancePunch> log = new ArrayList<>();
        for (String time : times) {
            log.add(scan(enrollmentNumber, date, time));
            fake().queue(device.getId(), List.copyOf(log));
            attendanceDevicePollService.pollDevices();
        }
        for (int i = 0; i < 2; i++) {
            fake().queue(device.getId(), List.copyOf(log));
            attendanceDevicePollService.pollDevices();
        }
    }

    @Test
    void pollDevices_repeatedTapReadAgainAfterALaterPunch_isStillIgnored() {
        AttendanceDeviceEntity device = createDevice();
        int number = uniqueEnrollmentNumber();
        UserEntity employee = createEnrolledUser(number);
        LocalDate twice = LocalDate.of(2027, 9, 4);
        LocalDate thrice = LocalDate.of(2027, 9, 5);
        LocalDate split = LocalDate.of(2027, 9, 6);

        pollGrowingLog(device, number, twice, "06:57:05", "06:57:08", "16:02:00");
        pollGrowingLog(device, number, thrice, "06:58:05", "06:58:08", "06:58:11", "16:03:00");
        pollGrowingLog(device, number, split, "08:53:01", "08:53:04", "14:03:01", "14:03:05", "16:56:00", "21:01:00", "21:01:03");

        assertThat(live(employee, twice)).containsExactly("IN 06:57:05", "OUT 16:02:00");
        assertThat(live(employee, thrice)).containsExactly("IN 06:58:05", "OUT 16:03:00");
        assertThat(live(employee, split)).containsExactly("IN 08:53:01", "OUT 14:03:01", "IN 16:56:00", "OUT 21:01:00");
    }

    @Test
    void pollDevices_repeatOfAScanCorrectedAway_doesNotComeBack() {
        AttendanceDeviceEntity device = createDevice();
        int number = uniqueEnrollmentNumber();
        UserEntity employee = createEnrolledUser(number);
        LocalDate date = LocalDate.of(2027, 9, 7);
        pollGrowingLog(device, number, date, "06:57:05", "06:57:08", "16:02:00");
        List<AttendancePunchEntity> scans = attendancePunchRepository
                .findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(employee.getId(), date.atStartOfDay(), date.plusDays(1).atStartOfDay());
        scans.forEach(p -> p.voidBy(employee.getId(), "test-correction", "came later", date.atTime(12, 0)));
        attendancePunchRepository.saveAllAndFlush(scans);

        pollGrowingLog(device, number, date, "06:57:05", "06:57:08", "16:02:00");

        assertThat(live(employee, date)).isEmpty();
    }

    @Test
    void pollDevices_punchArrivingAfterALaterOne_putsDirectionsInOrder() {
        AttendanceDeviceEntity device = createDevice();
        int number = uniqueEnrollmentNumber();
        UserEntity employee = createEnrolledUser(number);
        LocalDate date = LocalDate.of(2027, 9, 8);

        pollGrowingLog(device, number, date, "17:35:00", "07:52:00");

        assertThat(live(employee, date)).containsExactly("IN 07:52:00", "OUT 17:35:00");
    }

    /** V177 on days stored before the fix. Run twice: the second run must change nothing. */
    @Test
    void duplicateScanMigration_voidsRepeatsAndRestoresDirections() throws Exception {
        AttendanceDeviceEntity device = createDevice();
        int number = uniqueEnrollmentNumber();
        UserEntity employee = createEnrolledUser(number);
        LocalDate day = LocalDate.of(2027, 8, 1);
        store(employee, device, day, "06:57:05 IN", "06:57:08 IN", "16:02:00 OUT");
        store(employee, device, day.plusDays(1), "06:58:05 IN", "06:58:08 IN", "06:58:11 OUT", "16:03:00 OUT");
        store(employee, device, day.plusDays(2), "08:53:01 IN", "08:53:04 IN", "14:03:01 OUT", "14:03:05 OUT", "16:56:00 OUT", "21:01:00 IN");
        store(employee, null, day.plusDays(3), "09:00:00 OUT", "09:01:00 OUT");
        store(employee, device, day.plusDays(4), "07:52:00 OUT", "17:35:00 IN");
        store(employee, device, day.plusDays(5), "07:51:00 IN", "07:54:00 OUT");

        String sql = new String(getClass().getResourceAsStream("/db/migration/V177__void_duplicate_scans.sql").readAllBytes(), StandardCharsets.UTF_8);
        jdbc.execute(sql);
        List<LocalDateTime> voidedAt = voids(employee, day).stream().map(AttendancePunchEntity::getVoidedAt).toList();
        jdbc.execute(sql);

        assertThat(live(employee, day)).containsExactly("IN 06:57:05", "OUT 16:02:00");
        assertThat(live(employee, day.plusDays(1))).containsExactly("IN 06:58:05", "OUT 16:03:00");
        assertThat(live(employee, day.plusDays(2))).containsExactly("IN 08:53:01", "OUT 14:03:01", "IN 16:56:00", "OUT 21:01:00");
        assertThat(live(employee, day.plusDays(3))).containsExactly("OUT 09:00:00", "OUT 09:01:00");
        assertThat(live(employee, day.plusDays(4))).containsExactly("IN 07:52:00", "OUT 17:35:00");
        assertThat(live(employee, day.plusDays(5))).containsExactly("IN 07:51:00", "OUT 07:54:00");
        assertThat(voids(employee, day)).hasSize(5).allSatisfy(p -> {
            assertThat(p.getVoidedByUserId()).isNull();
            assertThat(p.getVoidReason()).isEqualTo("Duplicate scan removed automatically");
        });
        assertThat(voids(employee, day).stream().map(AttendancePunchEntity::getVoidedAt)).containsExactlyElementsOf(voidedAt);
    }

    private List<AttendancePunchEntity> voids(UserEntity employee, LocalDate from) {
        return attendancePunchRepository
                .findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(employee.getId(), from.atStartOfDay(), from.plusDays(10).atStartOfDay())
                .stream().filter(AttendancePunchEntity::isVoided).toList();
    }

    private void store(UserEntity employee, AttendanceDeviceEntity device, LocalDate date, String... punches) {
        for (String punch : punches) {
            String[] parts = punch.split(" ");
            AttendancePunchEntity entity = new AttendancePunchEntity();
            entity.setEmployeeUserId(employee.getId());
            entity.setPunchAt(date.atTime(LocalTime.parse(parts[0])));
            entity.setDirection(PunchDirection.valueOf(parts[1]));
            entity.setSource(device == null ? PunchSource.MANUAL : PunchSource.SCANNER);
            if (device == null) {
                entity.setRecordedByUserId(employee.getId());
            } else {
                entity.setDeviceId(device.getId());
                entity.setEnrollmentNumber(employee.getEnrollmentNumber());
            }
            attendancePunchRepository.saveAndFlush(entity);
        }
    }
}
