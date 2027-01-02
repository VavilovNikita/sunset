package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.entity.BookingSource;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.RoomRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Auto-cancels unconfirmed public bookings that have sat in {@code NEW} for too long, the same
 * way a hotel's own hold policy would release an unconfirmed reservation back to inventory. This
 * is the real bound on the "flood POST /bookings with fake reservations" business risk:
 * {@link com.sunsetbeach.security.BookingRateLimiter} only slows a single unproxied source down,
 * but it can be bypassed (rotating IPs, or a deployment with no trusted reverse proxy in front of
 * it). Without this sweep, a bypassed limiter could hold every room for months, since nothing
 * else in this codebase ever expires a booking - this is the only place that happens.
 *
 * <p>Deliberately scoped to {@link BookingSource#PUBLIC} only - a {@link BookingSource#STAFF}
 * booking from {@code POST /bookings/staff} was confirmed by a person at the front desk at
 * creation time and must never be silently cancelled out from under them.
 *
 * <p><b>Business-day window, not a flat calendar duration.</b> This hotel confirms bookings by a
 * person looking at each request - there's no deposit, no automatic confirmation, and nobody
 * works weekends. A flat 24-48h clock would auto-cancel a Friday-evening inquiry sometime over
 * the weekend, before anyone is back at a desk to look at it. Counting only weekdays
 * ({@link BusinessDayCounter}) means a request submitted just before a closed period gets the
 * same amount of *working* attention time as one submitted on a Monday morning.
 *
 * <p><b>A reminder before the cancellation, not just the cancellation itself.</b> Two silent
 * failure modes were both rejected: cancelling with no guest-facing email means a guest can show
 * up to a reservation that quietly stopped existing days ago; cancelling *with* one means an
 * automated "your booking has been cancelled" notice can reach a guest whose request simply
 * wasn't reviewed yet because it arrived right before a closed period - which reads as a
 * considered rejection, not what actually happened. The fix is to make the auto-cancellation a
 * rare event in practice: {@link EmailService#sendBookingExpiringReminderDigestEmail} nudges
 * ADMIN/MANAGER one business day before the deadline, so a human has a real chance to act
 * (confirm, decline, or extend the hold by touching the booking) before it ever reaches the
 * cutoff. Given that safety net, the actual auto-cancellation - now the exception, not the norm -
 * deliberately does NOT notify the guest (see {@link #sweepUnconfirmedPublicBookings()}): an
 * automated rejection is the wrong tone for "staff missed the reminder too", and
 * {@link BookingService#updateStatus} (the real, human-decided cancellation path) still emails
 * the guest exactly as before.
 *
 * <p>The reminder is one digest email per sweep, covering every booking that crossed the
 * threshold this run, not one email per booking - see
 * {@link EmailService#sendBookingExpiringReminderDigestEmail}'s javadoc for why a per-booking
 * email would turn the reminder into an amplification channel for the same flood attack this
 * class exists to contain.
 *
 * <p>Reuses {@link PrintService}'s {@code @Scheduled} background-sweep shape (a fixed-delay job
 * over a small filtered query, re-run periodically) rather than introducing a second scheduling
 * mechanism for what is the same kind of problem: a durable row that needs periodic follow-up
 * with no request driving it.
 *
 * <p>The auto-cancellation is audited via {@link AuditLogService#recordSystemAction} rather than
 * {@link AuditLogService#record}, using the same {@code BOOKING_STATUS_CHANGED} action a
 * human-driven cancellation uses (see {@link BookingService#updateStatus}) - this sweep runs on
 * its own thread with no authenticated {@code StaffPrincipal} to attribute the change to, and
 * {@code record} would silently write nothing there. See {@code recordSystemAction}'s own javadoc
 * for what it writes instead.
 */
@Service
public class BookingExpiryService {

    private static final Logger log = LoggerFactory.getLogger(BookingExpiryService.class);

    private final BookingRepository bookingRepository;
    private final RoomRepository roomRepository;
    private final EmailService emailService;
    private final AuditLogService auditLogService;
    private final SpaBookingCancellationService spaBookingCancellation;
    private final GymReservationService gymReservations;
    private final int expiryBusinessDays;
    private final Clock clock;
    private final TransactionTemplate tx;

    public BookingExpiryService(
            BookingRepository bookingRepository,
            RoomRepository roomRepository,
            EmailService emailService,
            AuditLogService auditLogService,
            SpaBookingCancellationService spaBookingCancellation,
            GymReservationService gymReservations,
            // 2 business days: a request that arrives Monday gets a staff reminder Tuesday and
            // expires Wednesday if still untouched; one that arrives Friday evening gets its
            // reminder Monday and expires Tuesday - the weekend costs it nothing. Long enough
            // that a genuine guest isn't punished for the hotel being closed, short enough that a
            // flood of fake NEW bookings self-heals within a couple of working days instead of
            // holding inventory for months.
            @Value("${app.booking.new-booking-expiry-business-days:2}") int expiryBusinessDays,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.bookingRepository = bookingRepository;
        this.roomRepository = roomRepository;
        this.emailService = emailService;
        this.auditLogService = auditLogService;
        this.spaBookingCancellation = spaBookingCancellation;
        this.gymReservations = gymReservations;
        this.expiryBusinessDays = expiryBusinessDays;
    }

    /**
     * From when the sweep cancels a request made at {@code createdAt} (both UTC, as the count of business days is): the
     * start of the day on which it has waited long enough. Shown to the desk next to each unanswered web request.
     */
    public LocalDateTime cancelsAt(LocalDateTime createdAt) {
        return BusinessDayCounter.addBusinessDays(createdAt.toLocalDate(), expiryBusinessDays).atStartOfDay();
    }

    /**
     * Every 15 minutes by default - frequent enough that both the reminder and the eventual
     * cancellation land within the same working day they're due, and cheap enough (one indexed
     * query over what's normally a tiny or empty NEW/PUBLIC set) that running it often costs
     * nothing.
     */
    @Scheduled(fixedDelayString = "${app.booking.expiry-sweep-interval-ms:900000}")
    public void sweepUnconfirmedPublicBookings() {
        // createdAt is UTC, so "today" is too - both sides of the business-day count in one zone.
        LocalDate today = TimestampFormat.nowUtc(clock).toLocalDate();
        List<BookingEntity> toRemind = new ArrayList<>();

        for (BookingEntity candidate : bookingRepository.findByStatusAndSource(BookingStatus.NEW, BookingSource.PUBLIC)) {
            int businessDaysWaiting = BusinessDayCounter.countBusinessDaysBetween(candidate.getCreatedAt().toLocalDate(), today);
            if (businessDaysWaiting >= expiryBusinessDays) {
                try {
                    tx.executeWithoutResult(status -> cancel(candidate.getId(), businessDaysWaiting));
                } catch (RuntimeException e) {
                    log.error("Could not auto-cancel unconfirmed public booking {} - the others go on, this one is tried again next time",
                            candidate.getId(), e);
                }
            } else if (businessDaysWaiting >= expiryBusinessDays - 1 && !candidate.isExpiryReminderSent()) {
                // Collected, not emailed immediately - see the class javadoc and
                // EmailService#sendBookingExpiringReminderDigestEmail for why every booking that
                // crosses the threshold this sweep goes into one email, not one each.
                toRemind.add(candidate);
            }
        }

        if (!toRemind.isEmpty()) {
            Map<String, RoomEntity> roomsByRoomId = new HashMap<>();
            roomRepository.findAllById(toRemind.stream().map(BookingEntity::getRoomId).distinct().toList())
                    .forEach(room -> roomsByRoomId.put(room.getId(), room));
            // Not sent = not reminded: the next sweep tries again, or the request would be cancelled with nobody warned.
            if (!emailService.sendBookingExpiringReminderDigestEmail(toRemind, roomsByRoomId)) {
                return;
            }
            for (BookingEntity reminded : toRemind) {
                tx.executeWithoutResult(status -> unconfirmedForUpdate(reminded.getId()).ifPresent(booking -> {
                    booking.setExpiryReminderSent(true);
                    bookingRepository.save(booking);
                }));
            }
        }
    }

    /**
     * The row locked and read afresh: staff may have confirmed it since the list was read (audit
     * finding H5) - their change waits for this one, or this one for theirs and then does nothing.
     */
    private Optional<BookingEntity> unconfirmedForUpdate(String bookingId) {
        return bookingRepository.findByIdForUpdate(bookingId).filter(booking -> booking.getStatus() == BookingStatus.NEW);
    }

    /** One booking in its own transaction: one that cannot be cancelled used to roll back, and so block, all the others. */
    private void cancel(String bookingId, int businessDaysWaiting) {
        BookingEntity booking = unconfirmedForUpdate(bookingId).orElse(null);
        if (booking == null) {
            return;
        }
        BookingStatus oldStatus = booking.getStatus();
        booking.setStatus(BookingStatus.CANCELLED);
        BookingEntity saved = bookingRepository.save(booking);
        // The guest is not coming - free the therapist and spa table they were booked on.
        spaBookingCancellation.onBookingCancelled(saved);
        gymReservations.onBookingEnded(saved, "Booking cancelled");
        log.info(
                "Auto-cancelled unconfirmed public booking {} ({} business day(s) unconfirmed) - guest not notified, "
                        + "see BookingExpiryService's javadoc",
                booking.getId(),
                businessDaysWaiting);
        // Deliberately NOT emailService.sendGuestStatusEmail(...) here - see the class
        // javadoc for why an automated guest-facing cancellation notice is the wrong
        // move for a request the hotel simply never got to, as opposed to one a human
        // actually declined via BookingService.updateStatus.
        String roomName = roomRepository.findById(saved.getRoomId()).map(RoomEntity::getName).orElse(saved.getRoomId());
        bookingRepository.flush(); // the history entry commits on its own: only once the change itself has been accepted
        auditLogService.recordSystemAction(
                AuditAction.BOOKING_STATUS_CHANGED,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Status changed from " + oldStatus.getValue() + " to " + saved.getStatus().getValue() + " for "
                        + saved.getGuestName() + " in " + roomName + " - auto-cancelled after " + businessDaysWaiting
                        + " business day(s) unconfirmed, guest not notified");
    }
}
