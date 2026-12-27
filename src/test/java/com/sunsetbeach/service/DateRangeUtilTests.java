package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** The month a price or availability calendar opens on when none is asked for is the hotel's, not UTC's. */
class DateRangeUtilTests {

    /** 1 January 2027, 02:00 in the hotel - still 31 December 2026 in UTC. */
    private static final Clock NEW_YEAR_NIGHT =
            Clock.fixed(Instant.parse("2026-12-31T19:00:00Z"), ZoneId.of("Asia/Bangkok"));

    @Test
    void noMonth_isTheHotelsMonth_beforeUtcHasTurnedOver() {
        assertThat(DateRangeUtil.parseMonthOrCurrent(null, NEW_YEAR_NIGHT)).isEqualTo(YearMonth.of(2027, 1));
        assertThat(DateRangeUtil.parseMonthOrCurrent(" ", NEW_YEAR_NIGHT)).isEqualTo(YearMonth.of(2027, 1));
        assertThat(DateRangeUtil.parseMonthOrCurrent("not-a-month", NEW_YEAR_NIGHT)).isEqualTo(YearMonth.of(2027, 1));
    }

    @Test
    void aGivenMonth_isKept() {
        assertThat(DateRangeUtil.parseMonthOrCurrent("2026-12", NEW_YEAR_NIGHT)).isEqualTo(YearMonth.of(2026, 12));
    }
}
