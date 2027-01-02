package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.entity.AttendanceDeviceEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.model.AttendanceDayCorrectionInput;
import com.sunsetbeach.model.AttendanceDaySummary;
import com.sunsetbeach.model.AttendancePunch;
import com.sunsetbeach.model.PunchDirection;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RosterEntryCreateInput;
import com.sunsetbeach.model.ShiftCode;
import com.sunsetbeach.model.TodayShiftState;
import com.sunsetbeach.model.TodayShiftStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Shifts that end after midnight, from the scan to the reports ({@link AttendanceWorkDays}). Every punch goes in
 * through the terminal's own path, which decides IN or OUT, so a wrong work day shows as a wrong direction too.
 */
class NightShiftTests extends NotificationTestBase {

    private static final LocalDate MON = LocalDate.of(2033, 5, 9);

    @Autowired private RosterExportService exportService;

    private UserEntity manager;
    private UserEntity employee;
    private AttendanceDeviceEntity terminal;

    @BeforeEach
    void people() {
        manager = user("Mgr", Role.MANAGER);
        employee = user("Night " + java.util.UUID.randomUUID(), Role.WAITER);
        employee.setEnrollmentNumber((int) (System.nanoTime() % 1_000_000_000) + 1);
        employee = userRepository.saveAndFlush(employee);
        terminal = healthyDevice("Front desk terminal");
    }

    private void on(LocalDate day, ShiftCode code) {
        rosterService.createEntry(new RosterEntryCreateInput(employee.getId(), day.toString(), code.getId()), manager.getId());
    }

    private PunchDirection scan(LocalDate day, String time) {
        LocalDateTime at = LocalDateTime.parse(day + "T" + time);
        attendanceService.ingestDevicePunch(terminal, employee.getEnrollmentNumber(), at, null);
        return punchRepository.findByEmployeeUserIdAndPunchAtBetweenOrderByPunchAt(employee.getId(), at, at).get(0).getDirection();
    }

    private Optional<AttendanceDaySummary> day(LocalDate day) {
        return attendanceService.summary(employee.getId(), day.getYear(), day.getMonthValue()).stream().filter(d -> d.getDate().equals(day.toString())).findFirst();
    }

    private int minutes(LocalDate day) {
        AttendanceDaySummary summary = day(day).orElseThrow();
        assertThat(summary.getIncomplete()).as("%s is complete", day).isFalse();
        return summary.getWorkedMinutes().get();
    }

    private TodayShiftStatus boardRow() {
        return attendanceService.getTodayShiftBoard().stream().filter(s -> s.getEmployeeUserId().equals(employee.getId())).findFirst().orElse(null);
    }

    @Test
    void twoNightsInARow_countEightHoursEach_onTheDayTheyBegan() {
        ShiftCode night = shiftCode("22:00", "06:00", manager);
        on(MON, night);
        on(MON.plusDays(1), night);

        assertThat(scan(MON, "21:55")).isEqualTo(PunchDirection.IN);
        assertThat(scan(MON.plusDays(1), "05:55")).isEqualTo(PunchDirection.OUT);
        assertThat(scan(MON.plusDays(1), "22:00")).isEqualTo(PunchDirection.IN);
        assertThat(scan(MON.plusDays(2), "06:00")).isEqualTo(PunchDirection.OUT);

        assertThat(minutes(MON)).isEqualTo(480);
        assertThat(minutes(MON.plusDays(1))).isEqualTo(480);
        assertThat(day(MON.plusDays(2)).orElseThrow().getPunches()).isEmpty();
        assertThat(day(MON).orElseThrow().getPunches()).extracting(AttendancePunch::getWorkDate).containsOnly(MON.toString());
    }

    @Test
    void aShiftThatBeginsBeforeTheNightIsOver_isSaved_withAWarning() {
        on(MON, shiftCode("22:00", "06:00", manager));
        var early = rosterService.createEntry(
                new RosterEntryCreateInput(employee.getId(), MON.plusDays(1).toString(), shiftCode("05:00", "13:00", manager).getId()), manager.getId());
        assertThat(early.getWarning()).contains("overlaps").contains("9 May 2033");

        var afterwards = rosterService.createEntry(
                new RosterEntryCreateInput(employee.getId(), MON.minusDays(1).toString(), shiftCode("14:00", "22:00", manager).getId()), manager.getId());
        assertThat(afterwards.getWarning()).isNull();
    }

    /** Two people correcting the same day at once: one set of punches stays, not both. */
    @Test
    void parallelCorrectionsOfOneDay_leaveOneSetOfPunches() throws Exception {
        on(MON, shiftCode("09:00", "18:00", manager));
        var barrier = new java.util.concurrent.CyclicBarrier(4);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            List<java.util.concurrent.Future<?>> done = new java.util.ArrayList<>();
            for (int i = 0; i < 4; i++) {
                done.add(pool.submit(() -> {
                    barrier.await();
                    return attendanceService.correctDay(
                            new AttendanceDayCorrectionInput(employee.getId(), MON.toString(), List.of("09:00", "18:00"), "race"), manager.getId());
                }));
            }
            for (var f : done) {
                try {
                    f.get();
                } catch (java.util.concurrent.ExecutionException e) { // the day already is what this one asks for
                    assertThat(e.getCause()).isInstanceOf(com.sunsetbeach.error.ValidationException.class).hasMessageContaining("already the day's punches");
                }
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(day(MON).orElseThrow().getPunches()).hasSize(2);
        assertThat(minutes(MON)).isEqualTo(540);
    }

    @Test
    void anEmptyTime_andAnImpossibleYear_areRefusedInWords() {
        assertThatThrownBy(() -> attendanceService.correctDay(
                        new AttendanceDayCorrectionInput(employee.getId(), MON.toString(), java.util.Arrays.asList("09:00", null), "x"), manager.getId()))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> attendanceService.summary(employee.getId(), 999_999, 1)).isInstanceOf(ValidationException.class);
    }

    @Test
    void fiveNights_areFortyHours_onTheScreenAndInTheReport() throws Exception {
        ShiftCode night = shiftCode("22:00", "06:00", manager);
        for (int i = 0; i < 5; i++) {
            on(MON.plusDays(i), night);
            scan(MON.plusDays(i), "22:00");
            scan(MON.plusDays(i + 1), "06:00");
        }
        clock.set("2033-05-20T10:00");

        int total = 0;
        for (int i = 0; i < 5; i++) total += minutes(MON.plusDays(i));
        assertThat(total).isEqualTo(40 * 60);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new java.io.ByteArrayInputStream(exportService.exportActuals(2033, 5, manager.getId())))) {
            Row header = null;
            Row row = null;
            for (Row r : workbook.getSheetAt(0)) {
                if (r.getCell(0) == null) continue;
                String first = r.getCell(0).toString();
                if (first.equals("Employee")) header = r;
                if (first.equals(employee.getName())) row = r;
            }
            java.util.Map<String, Double> values = new java.util.HashMap<>();
            for (var cell : header) {
                var value = row.getCell(cell.getColumnIndex());
                if (value != null && value.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) values.put(cell.toString(), value.getNumericCellValue());
            }
            assertThat(values).containsEntry("Days assigned", 5.0).containsEntry("Hours assigned", 40.0)
                    .containsEntry("Days present", 5.0).containsEntry("Hours worked", 40.0).containsEntry("Incomplete days", 0.0);
            // On time every night: no lateness, no "left early", nothing missed.
            for (Row r : workbook.getSheetAt(2)) {
                if (r.getCell(0) != null) assertThat(r.getCell(0).toString()).isNotEqualTo(employee.getName());
            }
        }
    }

    @Test
    void aBarEveningThatEndsAtHalfPastMidnight_closesTheEveningBefore() {
        ShiftCode bar = shiftCode("16:00", "23:30", manager);
        on(MON, bar);
        on(MON.plusDays(1), bar);

        scan(MON, "16:00");
        assertThat(scan(MON.plusDays(1), "00:30")).isEqualTo(PunchDirection.OUT);
        assertThat(scan(MON.plusDays(1), "15:58")).isEqualTo(PunchDirection.IN);
        assertThat(scan(MON.plusDays(1), "23:40")).isEqualTo(PunchDirection.OUT);

        assertThat(minutes(MON)).isEqualTo(510);
        assertThat(minutes(MON.plusDays(1))).isEqualTo(462);
    }

    @Test
    void ordinaryDays_areUnchanged() {
        ShiftCode day = shiftCode("07:00", "16:00", manager);
        for (int i = 0; i < 2; i++) {
            on(MON.plusDays(i), day);
            assertThat(scan(MON.plusDays(i), "06:50")).isEqualTo(PunchDirection.IN);
            assertThat(scan(MON.plusDays(i), "16:00")).isEqualTo(PunchDirection.OUT);
            assertThat(minutes(MON.plusDays(i))).isEqualTo(550);
        }
    }

    /** Forgot to clock out yesterday evening; this morning's arrival is an arrival, however early the shift starts. */
    @Test
    void aForgottenClockOut_doesNotSwallowTheNextMorningsClockIn() {
        ShiftCode early = shiftCode("06:00", "14:00", manager);
        on(MON, early);
        on(MON.plusDays(1), early);

        scan(MON, "06:00"); // and no clock-out
        assertThat(scan(MON.plusDays(1), "05:45")).isEqualTo(PunchDirection.IN);
        assertThat(scan(MON.plusDays(1), "14:00")).isEqualTo(PunchDirection.OUT);

        assertThat(day(MON).orElseThrow().getIncomplete()).isTrue();
        assertThat(minutes(MON.plusDays(1))).isEqualTo(495);
    }

    @Test
    void aForgottenClockOutOfANight_doesNotTurnTheNextEveningAround() {
        ShiftCode night = shiftCode("22:00", "06:00", manager);
        on(MON, night);
        on(MON.plusDays(1), night);

        scan(MON, "22:00"); // no clock-out in the morning
        assertThat(scan(MON.plusDays(1), "21:50")).isEqualTo(PunchDirection.IN);
        assertThat(scan(MON.plusDays(2), "06:00")).isEqualTo(PunchDirection.OUT);

        assertThat(day(MON).orElseThrow().getIncomplete()).isTrue();
        assertThat(minutes(MON.plusDays(1))).isEqualTo(490);
    }

    /** Scans the terminal hands over late and out of order end up with the same directions. */
    @Test
    void scansReadOutOfOrder_areStillInAndOut() {
        ShiftCode night = shiftCode("22:00", "06:00", manager);
        on(MON, night);
        scan(MON.plusDays(1), "06:00");
        scan(MON, "22:00");

        assertThat(attendanceService.list(employee.getId(), MON, MON, false)).extracting(AttendancePunch::getDirection)
                .containsExactly(PunchDirection.IN, PunchDirection.OUT);
        assertThat(minutes(MON)).isEqualTo(480);
    }

    /** Double taps are still one punch, at the end of a night as anywhere. */
    @Test
    void aDoubleTapAfterMidnight_isIgnored() {
        on(MON, shiftCode("22:00", "06:00", manager));
        scan(MON, "22:00");
        scan(MON.plusDays(1), "06:00");
        attendanceService.ingestDevicePunch(terminal, employee.getEnrollmentNumber(), LocalDateTime.parse(MON.plusDays(1) + "T06:01"), null);

        assertThat(attendanceService.list(employee.getId(), MON, MON.plusDays(1), false)).hasSize(2);
    }

    @Test
    void theTodayBoard_atTwoAtNight_showsYesterdaysShift() {
        ShiftCode night = shiftCode("22:00", "06:00", manager);
        on(TODAY.minusDays(1), night);
        on(TODAY, night);
        scan(TODAY.minusDays(1), "22:00");

        clock.set(DAY + "T02:00");
        assertThat(boardRow().getState()).isEqualTo(TodayShiftState.ON_SHIFT);
        assertThat(boardRow().getDate()).isEqualTo(TODAY.minusDays(1).toString());

        clock.set(DAY + "T06:30"); // stayed on: still on shift until they clock out
        assertThat(boardRow().getState()).isEqualTo(TodayShiftState.ON_SHIFT);
        scan(TODAY, "06:30");
        clock.set(DAY + "T06:31");
        assertThat(boardRow().getDate()).isEqualTo(DAY);
        assertThat(boardRow().getState()).isEqualTo(TodayShiftState.SCHEDULED);

        clock.set(DAY + "T23:00");
        assertThat(boardRow().getState()).isEqualTo(TodayShiftState.LATE);
        assertThat(boardRow().getDate()).isEqualTo(DAY);
    }

    @Test
    void lateForANight_isOneMessage_beforeAndAfterMidnight() {
        link(employee);
        settings(s -> {
            s.setQuietHoursEnabled(false);
            s.setAbsenceEnabled(false);
        });
        on(TODAY.minusDays(1), shiftCode("22:00", "06:00", manager));

        for (String now : List.of(TODAY.minusDays(1) + "T22:15", DAY + "T00:15", DAY + "T01:00")) {
            clock.set(now);
            touchDevice(terminal, now);
            scanService.runOnce();
        }
        assertThat(notificationsOf(employee, "LATE")).hasSize(1);
    }

    @Test
    void aDayIsCorrected_withATimeAfterMidnight() {
        scan(MON, "21:40");
        UserEntity admin = user("Admin", Role.ADMIN);

        List<AttendancePunch> after = attendanceService.correctDay(
                new AttendanceDayCorrectionInput(employee.getId(), MON.toString(), List.of("22:00", "06:00"), "terminal was off"), admin.getId());

        assertThat(after).extracting(p -> p.getPunchAt().toString()).containsExactly("2033-05-09T22:00+07:00", "2033-05-10T06:00+07:00");
        assertThat(after).extracting(AttendancePunch::getDirection).containsExactly(PunchDirection.IN, PunchDirection.OUT);
        // With no roster at all: the correction itself says which day they belong to.
        assertThat(minutes(MON)).isEqualTo(480);
        assertThat(day(MON.plusDays(1)).orElseThrow().getPunches()).isEmpty();
        assertThat(attendanceService.list(employee.getId(), MON, MON, true)).hasSize(3);
        assertThat(attendanceService.list(employee.getId(), MON.plusDays(1), MON.plusDays(1), true)).isEmpty();
    }

    @Test
    void aCorrectionThatRunsIntoTheNextDay_isRefused() {
        ShiftCode day = shiftCode("05:00", "14:00", manager);
        on(MON.plusDays(1), day);
        UserEntity admin = user("Admin", Role.ADMIN);
        attendanceService.correctDay(new AttendanceDayCorrectionInput(employee.getId(), MON.plusDays(1).toString(), List.of("05:00", "14:00"), "x"), admin.getId());

        assertThatThrownBy(() -> attendanceService.correctDay(
                        new AttendanceDayCorrectionInput(employee.getId(), MON.toString(), List.of("22:00", "06:00"), "x"), admin.getId()))
                .isInstanceOfSatisfying(ValidationException.class, e -> assertThat(e.getFieldErrors().get("times").toString()).contains("run into 10 May 2033"));
    }

    /** Passing the terminal again on the way out used to become the next day's clock-in, and every night after it read backwards. */
    @Test
    void anExtraScanAfterAClosedNight_staysWithThatNight_andTheNextNightsAreRight() {
        ShiftCode night = shiftCode("22:00", "06:00", manager);
        on(MON, night);
        on(MON.plusDays(1), night);
        scan(MON, "22:00");
        scan(MON.plusDays(1), "06:00");
        scan(MON.plusDays(1), "06:20");

        assertThat(scan(MON.plusDays(1), "22:00")).isEqualTo(PunchDirection.IN);
        assertThat(scan(MON.plusDays(2), "06:00")).isEqualTo(PunchDirection.OUT);
        assertThat(minutes(MON.plusDays(1))).isEqualTo(480);
        assertThat(day(MON.plusDays(2)).map(d -> d.getPunches().size()).orElse(0)).isZero();
    }
}
