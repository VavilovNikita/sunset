package com.sunsetbeach.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Date-range helpers mirroring lib/bookings.ts. LocalDate has no time/zone component, so
 * unlike the JS version (which has to do all its math in Date.UTC to avoid local-timezone
 * calendar-day drift) there's no UTC pitfall to route around here.
 */
public final class DateRangeUtil {

    public static final int MAX_RANGE_DAYS = 366;

    private DateRangeUtil() {
    }

    /** Inclusive list of calendar dates between {@code from} and {@code to}. */
    public static List<LocalDate> eachDateInRange(LocalDate from, LocalDate to) {
        List<LocalDate> dates = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            dates.add(d);
        }
        return dates;
    }

    /** Nights of a stay: [checkIn, checkOut) - the checkout day itself isn't a night. */
    public static List<LocalDate> getNights(LocalDate checkIn, LocalDate checkOut) {
        List<LocalDate> nights = new ArrayList<>();
        for (LocalDate d = checkIn; d.isBefore(checkOut); d = d.plusDays(1)) {
            nights.add(d);
        }
        return nights;
    }

    /**
     * Parses a "YYYY-MM" month key, defaulting to the hotel's current month. It used to default to the UTC
     * month, so on the 1st of a month the previous one was answered until 07:00 in the hotel.
     */
    public static YearMonth parseMonthOrCurrent(String monthParam, Clock hotelClock) {
        if (monthParam == null || monthParam.isBlank()) {
            return YearMonth.now(hotelClock);
        }
        try {
            return YearMonth.parse(monthParam);
        } catch (DateTimeParseException e) {
            return YearMonth.now(hotelClock);
        }
    }
}
