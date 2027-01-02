package com.sunsetbeach.service;

import com.sunsetbeach.error.ValidationException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * A "day" in a date filter is a hotel (Asia/Bangkok) day, but every timestamp column holds UTC
 * wall-clock - so the boundary of a day is the hotel's local midnight expressed in UTC. Cutting at
 * {@code day.atStartOfDay()} (UTC midnight) put a payment taken at 02:00 Bangkok on the previous
 * day. One conversion for every date filter over a {@code createdAt}/{@code openedAt}-style column:
 * compare with {@code >= startUtc(from)} and {@code < startUtc(to.plusDays(1))}. See
 * {@link ReportDateRange}, which does the same for the report endpoints.
 */
final class HotelDay {

    private static final int FIRST_YEAR = 1900;
    private static final int LAST_YEAR = 2200;

    private HotelDay() {
    }

    /**
     * A date nobody can have meant is a 400 on its own field. {@code 9999-12-31} or
     * {@code +999999999-12-31} is a date to Java, but the day after it, or the same moment in UTC,
     * is one PostgreSQL or Java cannot hold - which surfaced as a 500. Null passes.
     */
    static LocalDate requireSensible(String field, LocalDate day) {
        if (day != null && (day.getYear() < FIRST_YEAR || day.getYear() > LAST_YEAR)) {
            throw ValidationException.field(field, "Choose a date between " + FIRST_YEAR + " and " + LAST_YEAR + ".");
        }
        return day;
    }

    /** The same for a year and month given as numbers. */
    static java.time.YearMonth requireSensibleMonth(int year, int month) {
        if (year < FIRST_YEAR || year > LAST_YEAR) {
            throw ValidationException.field("year", "Choose a year between " + FIRST_YEAR + " and " + LAST_YEAR + ".");
        }
        return java.time.YearMonth.of(year, month);
    }

    /** A page so far on that its offset does not fit in an int is a 400, not a database failure. */
    static void requirePageInReach(int page, int pageSize) {
        if ((long) page * pageSize > Integer.MAX_VALUE) {
            throw ValidationException.field("page", "There is no such page.");
        }
    }

    static LocalDateTime startUtc(LocalDate day, ZoneId hotelZone) {
        return day.atStartOfDay(hotelZone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}
