package com.sunsetbeach.service;

import com.sunsetbeach.mapper.PriceFormat;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Small pure helpers every report uses: money, percentage and ratio text, date min/max, indexing rows.
 * The reports themselves stay in {@link ReportService}, which owns their read-only transactions and
 * the one shared population of sold nights ({@code segmentsInRange}).
 */
final class ReportFormatting {

    private ReportFormatting() {
    }

    static String money(BigDecimal value) {
        return PriceFormat.asDecimalString(value.setScale(2, RoundingMode.HALF_UP));
    }

    /** part / whole × 100, two decimals; null when whole is zero. */
    static String percent(BigDecimal part, BigDecimal whole) {
        return whole.signum() == 0 ? null : money(part.multiply(ReportService.HUNDRED).divide(whole, ReportService.MC));
    }

    /** part / whole, two decimals; null when whole is zero. */
    static String ratio(BigDecimal part, BigDecimal whole) {
        return whole.signum() == 0 ? null : money(part.divide(whole, ReportService.MC));
    }

    static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    static <T> Map<String, T> byId(List<T> rows, Function<T, String> id) {
        return rows.stream().collect(Collectors.toMap(id, r -> r));
    }

    /** Revenue descending, then key ascending so equal-revenue rows come back in a stable order. */
    static <K extends Comparable<? super K>> Comparator<Map.Entry<K, ReportService.Tally>> byRevenueDesc() {
        return Comparator.comparing((Map.Entry<K, ReportService.Tally> e) -> e.getValue().revenue).reversed()
                .thenComparing(Map.Entry::getKey);
    }
}
