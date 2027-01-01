package com.sunsetbeach.service;

import com.sunsetbeach.entity.ShiftCodeEntity;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * When a shift code's intervals really are on a given day. An end that is not after its start is on the next day
 * (22:00-06:00, 16:00-00:00); only the last interval can do that (V190). Every reader that needs a moment or a length
 * asks here - {@code date.atTime(endTime)} and {@code Duration.between(start, end)} are wrong for a night shift.
 */
final class ShiftTimes {

    private ShiftTimes() {
    }

    record Interval(LocalDateTime start, LocalDateTime end) {
    }

    /** The code's intervals for the shift that begins on {@code date}, in order; empty for a code with no fixed times. */
    static List<Interval> on(LocalDate date, ShiftCodeEntity code) {
        List<Interval> intervals = new ArrayList<>(2);
        if (code != null && code.getStartTime1() != null) intervals.add(interval(date, code.getStartTime1(), code.getEndTime1()));
        if (code != null && code.getStartTime2() != null) intervals.add(interval(date, code.getStartTime2(), code.getEndTime2()));
        return intervals;
    }

    static boolean endsNextDay(LocalTime start, LocalTime end) {
        return !end.isAfter(start);
    }

    /** True for a night shift: the last interval ends on the day after it began. */
    static boolean crossesMidnight(ShiftCodeEntity code) {
        if (code == null || code.getStartTime1() == null) return false;
        return code.getStartTime2() != null
                ? endsNextDay(code.getStartTime2(), code.getEndTime2())
                : endsNextDay(code.getStartTime1(), code.getEndTime1());
    }

    /** Planned minutes of the whole code; 0 for a code with no fixed times. */
    static long minutes(ShiftCodeEntity code) {
        return on(LocalDate.EPOCH, code).stream().mapToLong(i -> Duration.between(i.start(), i.end()).toMinutes()).sum();
    }

    private static Interval interval(LocalDate date, LocalTime start, LocalTime end) {
        return new Interval(date.atTime(start), (endsNextDay(start, end) ? date.plusDays(1) : date).atTime(end));
    }
}
