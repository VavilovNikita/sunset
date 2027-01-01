package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.FolioPaymentEntity;
import com.sunsetbeach.entity.PaymentEntity;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.FolioPaymentKind;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.PaymentMethod;
import com.sunsetbeach.entity.OverstayChargeEntity;
import com.sunsetbeach.repository.FolioPaymentRepository;
import com.sunsetbeach.repository.OverstayChargeRepository;
import com.sunsetbeach.repository.PaymentRepository;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * The one place a booking's folio is computed - "what does this guest owe". Never stored. Lives in
 * its own bean (not in {@link BookingService}) so {@code BookingMapper} can put {@code
 * Booking.balanceDue} on every booking the API returns without a dependency cycle, and so the lists
 * can compute it for a whole page in two queries instead of two per row.
 *
 * <p>Charged: the room ({@code totalPrice} + {@code earlyDepartureFee}; nothing for a {@code
 * CANCELLED} booking, and nothing for a guest marked {@code NO_SHOW} - the stay never happened and
 * the hotel does not bill it; whatever else was charged to the booking still counts) and every {@code ROOM_CHARGE} {@link PaymentEntity}. Collected: every {@link
 * FolioPaymentEntity}, applied to the POS charges that were on the folio when it was taken and then to the room - so
 * "owes for the bar" clears before the room does, matching how the desk collects. A charge made <i>after</i> a payment
 * never takes back money that already went to the room ({@link #paidToChargesFirst}): it is simply owed, unless the guest
 * has a credit. A booking marked {@code PAID}
 * by hand had the rest of its room collected outside this system (an OTA prepayment, a bank
 * transfer): that remainder is {@code settledOutside}. Once folio payments cover the room, {@code
 * BookingService#recordFolioPayment} sets {@code PAID} itself, and {@code settledOutside} is zero -
 * which is why it's derived from what folio payments cover, not from {@code PAID} alone.
 *
 * <p>Also charged: the <b>overstay</b> - the nights a checked-in guest stayed past {@code checkOut}, one {@link
 * OverstayChargeEntity} each ({@link OverstayChargeService}), as a line of its own between the room and the POS
 * charges. Folio payments reach it last (POS charges, then the room, then the overstay), so the room still turns
 * {@code PAID} on its own terms and a {@code PAID} booking whose guest then stays on simply owes the new nights.
 * {@code settledOutside} never covers it: "collected outside" was said about the room that was booked.
 */
@Component
public class BookingFolioCalculator {

    private final PaymentRepository paymentRepository;
    private final FolioPaymentRepository folioPaymentRepository;
    private final OverstayChargeRepository overstayChargeRepository;
    private final java.time.Clock clock;

    public BookingFolioCalculator(
            PaymentRepository paymentRepository,
            FolioPaymentRepository folioPaymentRepository,
            OverstayChargeRepository overstayChargeRepository,
            java.time.Clock clock) {
        this.clock = clock;
        this.overstayChargeRepository = overstayChargeRepository;
        this.paymentRepository = paymentRepository;
        this.folioPaymentRepository = folioPaymentRepository;
    }

    public FolioBreakdown breakdown(BookingEntity booking) {
        List<PaymentEntity> charges = paymentRepository.findByBookingIdAndMethod(booking.getId(), PaymentMethod.ROOM_CHARGE);
        List<FolioPaymentEntity> payments = folioPaymentRepository.findByBookingIdOrderByCreatedAtAsc(booking.getId());
        return build(booking, charges, payments, overstayChargeRepository.findByBookingIdAndVoidedAtIsNull(booking.getId()));
    }

    public BigDecimal balanceDue(BookingEntity booking) {
        return breakdown(booking).balanceDue();
    }

    /**
     * {@code Booking.owes}: whether a positive {@code balanceDue} is a debt that has already fallen
     * due, as opposed to money that will be collected for a stay that has not started. True for a
     * guest in the house or gone ({@code CHECKED_IN} - an overdue one included - or {@code
     * CHECKED_OUT}), for a {@code CANCELLED} booking (what is left on it is charges, the room is
     * not owed) and for a stay whose dates are over; false for a no-show with nothing else charged
     * (the balance is zero) and for a booking that has not arrived yet, however unpaid.
     */
    /**
     * A booking whose dates have passed and whose guest never checked in (not cancelled, not marked
     * no-show): the room is not a debt - the desk is asked to mark it no-show or cancel it (night
     * audit, "Not arrived"). Other charges on it still count.
     */
    public static boolean neverArrivedAndOver(BookingEntity booking, java.time.LocalDate today) {
        return booking.getStatus() != BookingStatus.CANCELLED
                && booking.getOccupancyStatus() == OccupancyStatus.EXPECTED
                && booking.getCheckOut().isBefore(today);
    }

    /**
     * Nobody slept in the room this booking was made for: marked no-show, or its dates are over and the guest never checked
     * in. The room is not owed ({@link FolioBreakdown#roomOwed}), and the reports count no room night and no room revenue
     * for it ({@link ReportService#segmentsInRange}). A cancelled booking is a separate question, asked before this one.
     */
    public static boolean nobodyCame(BookingEntity booking, java.time.LocalDate today) {
        return booking.getOccupancyStatus() == OccupancyStatus.NO_SHOW || neverArrivedAndOver(booking, today);
    }

    public static boolean debtHasFallenDue(BookingEntity booking, BigDecimal balanceDue, java.time.LocalDate today) {
        if (balanceDue.signum() <= 0) {
            return false;
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return true;
        }
        return switch (booking.getOccupancyStatus()) {
            case CHECKED_IN, CHECKED_OUT -> true;
            // Not arrived: the room is not owed (neverArrivedAndOver / no-show); any balance left is other charges.
            case EXPECTED, NO_SHOW -> booking.getCheckOut().isBefore(today);
        };
    }

    /** {@link #breakdown} for many bookings at once: one query for the POS charges, one for the payments. */
    public Map<String, FolioBreakdown> breakdowns(Collection<BookingEntity> bookings) {
        if (bookings.isEmpty()) {
            return Map.of();
        }
        List<String> ids = bookings.stream().map(BookingEntity::getId).toList();
        Map<String, List<PaymentEntity>> chargesByBooking =
                paymentRepository.findByBookingIdInAndMethod(ids, PaymentMethod.ROOM_CHARGE).stream()
                        .collect(Collectors.groupingBy(PaymentEntity::getBookingId));
        Map<String, List<FolioPaymentEntity>> paymentsByBooking = folioPaymentRepository.findByBookingIdIn(ids).stream()
                .collect(Collectors.groupingBy(FolioPaymentEntity::getBookingId));
        Map<String, List<OverstayChargeEntity>> overstayByBooking = overstayChargeRepository.findByBookingIdInAndVoidedAtIsNull(ids).stream()
                .collect(Collectors.groupingBy(OverstayChargeEntity::getBookingId));
        Map<String, FolioBreakdown> result = new HashMap<>();
        for (BookingEntity booking : bookings) {
            result.put(
                    booking.getId(),
                    build(booking, chargesByBooking.getOrDefault(booking.getId(), List.of()), paymentsByBooking.getOrDefault(booking.getId(), List.of()),
                    overstayByBooking.getOrDefault(booking.getId(), List.of())));
        }
        return result;
    }

    private FolioBreakdown build(BookingEntity booking, List<PaymentEntity> charges, List<FolioPaymentEntity> payments, List<OverstayChargeEntity> overstay) {
        BigDecimal roomChargesGross = charges.stream().map(PaymentEntity::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal paid = payments.stream().map(FolioPaymentEntity::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overstayAmount = overstay.stream().map(OverstayChargeEntity::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new FolioBreakdown(
                booking.getTotalPrice(), booking.getEarlyDepartureFee(), roomChargesGross, charges.size(), paid, booking.getStatus(), booking.getOccupancyStatus(), neverArrivedAndOver(booking, java.time.LocalDate.now(clock)),
                overstay.size(), overstayAmount, overstay.stream().anyMatch(c -> c.getDate().equals(java.time.LocalDate.now(clock))),
                paidToChargesFirst(charges, payments));
    }

    /**
     * How much of the folio payments went to POS charges because those charges were already on the folio, and still unpaid,
     * when the money was taken. The order matters only for what is left for the room: a guest who paid for the room and then
     * charges dinner to it owes the dinner. Laying all payments over all charges at once let the dinner "use up" the room's
     * money, and on a {@code PAID} booking the hole read as {@code settledOutside} - the dinner was silently written off.
     */
    static BigDecimal paidToChargesFirst(List<PaymentEntity> charges, List<FolioPaymentEntity> payments) {
        List<PaymentEntity> chargesInOrder = charges.stream().sorted(Comparator.comparing(PaymentEntity::getCreatedAt)).toList();
        BigDecimal unpaid = BigDecimal.ZERO;
        BigDecimal result = BigDecimal.ZERO;
        int next = 0;
        BigDecimal toRoom = BigDecimal.ZERO; // whatever did not go to the charges
        for (FolioPaymentEntity payment : standing(payments)) {
            while (next < chargesInOrder.size() && !chargesInOrder.get(next).getCreatedAt().isAfter(payment.getCreatedAt())) {
                unpaid = unpaid.add(chargesInOrder.get(next++).getAmount());
            }
            // A refund gives back what was collected beyond the charges first; the charges lose their money only after that.
            BigDecimal taken = payment.getAmount().signum() < 0
                    ? payment.getAmount().add(toRoom).min(BigDecimal.ZERO)
                    : payment.getAmount().min(unpaid);
            toRoom = toRoom.add(payment.getAmount().subtract(taken));
            unpaid = unpaid.subtract(taken);
            result = result.add(taken);
        }
        return result;
    }

    /** The payments and refunds that were not cancelled, in the order they were made: a cancelled one is as if it had never been. */
    private static List<FolioPaymentEntity> standing(List<FolioPaymentEntity> payments) {
        java.util.Set<String> cancelled = payments.stream()
                .map(FolioPaymentEntity::getCancelsPaymentId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        return payments.stream()
                .filter(p -> p.getKind() != FolioPaymentKind.CANCELLATION && !cancelled.contains(p.getId()))
                .sorted(Comparator.comparing(FolioPaymentEntity::getCreatedAt))
                .toList();
    }

    public record FolioBreakdown(
            BigDecimal stayPrice,
            BigDecimal earlyDepartureFee,
            BigDecimal roomChargesGross,
            int roomChargeCount,
            BigDecimal paid,
            BookingStatus status,
            OccupancyStatus occupancy,
            boolean neverArrivedAndOver,
            int overstayNights,
            BigDecimal overstayAmount,
            boolean overstayIncludesTonight,
            BigDecimal paidToChargesFirst) {

        /** A folio whose POS charges were all there before any payment was taken. */
        public FolioBreakdown(
                BigDecimal stayPrice, BigDecimal earlyDepartureFee, BigDecimal roomChargesGross, int roomChargeCount, BigDecimal paid,
                BookingStatus status, OccupancyStatus occupancy, boolean neverArrivedAndOver, int overstayNights, BigDecimal overstayAmount,
                boolean overstayIncludesTonight) {
            this(stayPrice, earlyDepartureFee, roomChargesGross, roomChargeCount, paid, status, occupancy, neverArrivedAndOver, overstayNights,
                    overstayAmount, overstayIncludesTonight, paid.min(roomChargesGross));
        }

        /** A folio with no overstay - everything that is not a guest staying past check-out. */
        public FolioBreakdown(
                BigDecimal stayPrice, BigDecimal earlyDepartureFee, BigDecimal roomChargesGross, int roomChargeCount, BigDecimal paid,
                BookingStatus status, OccupancyStatus occupancy, boolean neverArrivedAndOver) {
            this(stayPrice, earlyDepartureFee, roomChargesGross, roomChargeCount, paid, status, occupancy, neverArrivedAndOver, 0, BigDecimal.ZERO, false);
        }

        /** The overstay as owed: nothing for a cancelled booking or a no-show - they never get one (the nights, if any, are voided). */
        public BigDecimal overstayOwed() {
            return status == BookingStatus.CANCELLED || occupancy == OccupancyStatus.NO_SHOW ? BigDecimal.ZERO : overstayAmount;
        }

        public int overstayNightsOwed() {
            return status == BookingStatus.CANCELLED || occupancy == OccupancyStatus.NO_SHOW ? 0 : overstayNights;
        }

        /** The same folio with the room priced at {@code price} - the check-out preview's "nights stayed only" choice. */
        public FolioBreakdown withStayPrice(BigDecimal price) {
            return new FolioBreakdown(price, earlyDepartureFee, roomChargesGross, roomChargeCount, paid, status, occupancy, neverArrivedAndOver, overstayNights, overstayAmount, overstayIncludesTonight, paidToChargesFirst);
        }

        /**
         * Where the booking's money stands - {@code Booking.settlement}. Computed from the same {@link #balanceDue} and
         * {@link #creditBalance} the folio shows; {@code PAID} says only that the room was paid.
         */
        public com.sunsetbeach.model.SettlementStatus settlement() {
            if (balanceDue().signum() > 0) {
                return com.sunsetbeach.model.SettlementStatus.OWES;
            }
            return creditBalance().signum() > 0 ? com.sunsetbeach.model.SettlementStatus.CREDIT : com.sunsetbeach.model.SettlementStatus.SETTLED;
        }

        /** The room as owed: nothing once the booking is cancelled, nothing for a no-show or a past stay nobody arrived for. */
        public BigDecimal roomOwed() {
            return status == BookingStatus.CANCELLED || occupancy == OccupancyStatus.NO_SHOW || neverArrivedAndOver
                    ? BigDecimal.ZERO
                    : stayPrice.add(earlyDepartureFee);
        }

        public BigDecimal folioTotal() {
            return roomOwed().add(overstayOwed()).add(roomChargesGross);
        }

        /** What the POS charges got: their own share, and whatever is left over once the room is covered (a credit). */
        public BigDecimal paidToCharges() {
            return paid.subtract(paidToRoom()).min(roomChargesGross);
        }

        public BigDecimal roomChargesOutstanding() {
            return roomChargesGross.subtract(paidToCharges());
        }

        /** Folio payments that went to the room, after the POS charges that were there before them were covered. */
        public BigDecimal paidToRoom() {
            return paid.subtract(paidToChargesFirst).min(roomOwed());
        }

        public BigDecimal settledOutside() {
            return status == BookingStatus.PAID ? roomOwed().subtract(paidToRoom()) : BigDecimal.ZERO;
        }

        public BigDecimal balanceDue() {
            return folioTotal().subtract(paid).subtract(settledOutside()).max(BigDecimal.ZERO);
        }

        public BigDecimal creditBalance() {
            return paid.subtract(folioTotal()).max(BigDecimal.ZERO);
        }

        /** Everything that is there for the room, whatever it costs: what is on it now, any credit, and what was settled outside. */
        public BigDecimal availableForTheRoom() {
            return paid.subtract(paidToChargesFirst).add(settledOutside());
        }

        /** The guest's credit if the stay were priced at {@code price}, what was settled outside counted as paid. */
        public BigDecimal creditAtStayPrice(BigDecimal price) {
            return paid.add(settledOutside()).subtract(withStayPrice(price).folioTotal()).max(BigDecimal.ZERO);
        }

        /** True once folio payments alone cover the whole room - what auto-PAID waits for. */
        public boolean roomCoveredByPayments() {
            return roomOwed().signum() > 0 && paidToRoom().compareTo(roomOwed()) >= 0;
        }

        /**
         * The same folio with the room owed even though nobody has come (a no-show, dates over with no arrival). What was paid
         * for that room, and whether a new price is covered by it, are questions about the stay as it would be if the guest
         * turned up - asked of a room that "is not owed" the answer is always "nothing", and a dearer stay stayed PAID.
         */
        public FolioBreakdown asIfTheGuestComes() {
            return new FolioBreakdown(stayPrice, earlyDepartureFee, roomChargesGross, roomChargeCount, paid, status,
                    occupancy == OccupancyStatus.NO_SHOW ? OccupancyStatus.EXPECTED : occupancy, false, overstayNights, overstayAmount,
                    overstayIncludesTonight, paidToChargesFirst);
        }

        /**
         * The same folio as if the booking were not yet {@code PAID} and not {@code CANCELLED}: what
         * is really outstanding before anyone writes the rest of the room off as settled outside
         * the system. This is the figure a change into {@code PAID} has to be paid against - read
         * from a {@code CANCELLED} booking it would otherwise be only the POS charges, and read
         * from a {@code PAID} one it would be zero.
         */
        public FolioBreakdown asUnsettled() {
            return new FolioBreakdown(stayPrice, earlyDepartureFee, roomChargesGross, roomChargeCount, paid, BookingStatus.CONFIRMED, occupancy, neverArrivedAndOver, overstayNights, overstayAmount, overstayIncludesTonight, paidToChargesFirst);
        }
    }
}
