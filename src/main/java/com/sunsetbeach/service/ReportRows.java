package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSource;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingPurpose;
import com.sunsetbeach.model.MarketSegment;
import com.sunsetbeach.model.MarketSegmentRow;
import com.sunsetbeach.model.OccupancyReportRow;
import com.sunsetbeach.model.RevenueCode;
import com.sunsetbeach.model.RevenueStatisticRow;
import com.sunsetbeach.model.TopProductionRow;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Turns an already-computed tally into a report row, and classifies a booking into a producer or a
 * market segment. Pure - {@link ReportService} reads the data (inside its read-only transaction, from
 * {@code segmentsInRange}) and calls these; nothing here queries.
 */
final class ReportRows {

    private ReportRows() {
    }

    static OccupancyReportRow occupancyRow(String roomId, String roomName, long units, long nights, long sold, BigDecimal revenue) {
        long available = units * nights;
        BigDecimal availableDec = BigDecimal.valueOf(available);
        BigDecimal soldDec = BigDecimal.valueOf(sold);
        return new OccupancyReportRow(
                roomId,
                roomName,
                Math.toIntExact(units),
                Math.toIntExact(available),
                Math.toIntExact(sold),
                available == 0 ? null : ReportFormatting.money(soldDec.multiply(ReportService.HUNDRED).divide(availableDec, ReportService.MC)),
                ReportFormatting.money(revenue),
                sold == 0 ? null : ReportFormatting.money(revenue.divide(soldDec, ReportService.MC)),
                available == 0 ? null : ReportFormatting.money(revenue.divide(availableDec, ReportService.MC)));
    }

    static TopProductionRow topProductionRow(String producer, String label, ReportService.RoomNightTally tally, ReportService.RoomNightTally total) {
        return new TopProductionRow(
                producer,
                label,
                tally.nightsInt(),
                ReportFormatting.percent(BigDecimal.valueOf(tally.nights), BigDecimal.valueOf(total.nights)),
                ReportFormatting.money(tally.revenue),
                ReportFormatting.percent(tally.revenue, total.revenue),
                tally.nights == 0 ? null : ReportFormatting.money(tally.revenue.divide(BigDecimal.valueOf(tally.nights), ReportService.MC)));
    }

    /** Top production's grouping key: a {@link BookingChannel} value, or the purpose for a comp/house-use stay. */
    static String producerOf(BookingEntity booking) {
        return switch (booking.getPurpose()) {
            case COMPLIMENTARY, HOUSE_USE -> booking.getPurpose().getValue();
            case STANDARD -> booking.getChannel().getValue();
        };
    }

    static String producerLabel(String producer) {
        if (producer.equals(BookingPurpose.COMPLIMENTARY.getValue())) return "Complimentary";
        if (producer.equals(BookingPurpose.HOUSE_USE.getValue())) return "House Use";
        return ReportService.channelLabel(BookingChannel.fromValue(producer));
    }

    static MarketSegmentRow marketSegmentRow(MarketSegment segment, ReportService.RoomNightTally tally, ReportService.RoomNightTally total) {
        return new MarketSegmentRow(
                segment,
                tally.nightsInt(),
                ReportFormatting.percent(BigDecimal.valueOf(tally.nights), BigDecimal.valueOf(total.nights)),
                Math.toIntExact(tally.guests),
                ReportFormatting.percent(BigDecimal.valueOf(tally.guests), BigDecimal.valueOf(total.guests)),
                ReportFormatting.money(tally.revenue),
                ReportFormatting.percent(tally.revenue, total.revenue),
                tally.nights == 0 ? null : ReportFormatting.money(tally.revenue.divide(BigDecimal.valueOf(tally.nights), ReportService.MC)));
    }

    /**
     * {@code OTHER} splits by where the booking came from. From SiteMinder it is an OTA whose name
     * has no channel value here ({@code SiteMinderImportService#mapChannel}) - still an online
     * agent. Entered by staff it means "not recorded" (every staff booking from before the channel
     * field defaults to it), and counting those as OTA credited online agents with walk-ins and
     * phone bookings - so they get their own {@code OTH} line instead of the legacy sheet's five.
     */
    static MarketSegment marketSegmentOf(BookingEntity booking) {
        return switch (booking.getPurpose()) {
            case COMPLIMENTARY -> MarketSegment.COM;
            case HOUSE_USE -> MarketSegment.HFO;
            case STANDARD -> switch (booking.getChannel()) {
                // AGENT (a travel agent) has no segment of its own in the six-line Z360 layout: closest is OTA, an
                // intermediary sale; Hotelbeds is a wholesaler of the same kind.
                case BOOKING_COM, AIRBNB, AGODA, EXPEDIA, CTRIP, HOTELBEDS, AGENT -> MarketSegment.OTA;
                case OTHER -> booking.getSource() == BookingSource.SITEMINDER ? MarketSegment.OTA : MarketSegment.OTH;
                case WALK_IN -> MarketSegment.WLK;
                case DIRECT, PHONE -> MarketSegment.DIR;
            };
        };
    }

    static RevenueStatisticRow revenueStatisticRow(RevenueCode code, BigDecimal gross, BigDecimal vat) {
        return new RevenueStatisticRow(code, ReportFormatting.money(gross), ReportFormatting.money(vat), ReportFormatting.money(gross.subtract(vat)));
    }

    /**
     * {@code CHECKED_IN}, or {@code CHECKED_OUT} on a later day than the night (only possible
     * for a past night) - so a past night's list still shows who was here then. {@code
     * checkedOutAt} is the shared clock's instant as UTC wall-clock ({@code
     * BookingOccupancyService#nowUtc}), compared like every {@code @CreationTimestamp} in {@link
     * ReportDateRange}; check-out is its only writer and always sets it.
     */
    static boolean wasInHouse(BookingEntity booking, LocalDateTime nextMorningUtc) {
        return switch (booking.getOccupancyStatus()) {
            case CHECKED_IN -> true;
            case CHECKED_OUT -> booking.getCheckedOutAt() != null && !booking.getCheckedOutAt().isBefore(nextMorningUtc);
            case EXPECTED, NO_SHOW -> false;
        };
    }
}
