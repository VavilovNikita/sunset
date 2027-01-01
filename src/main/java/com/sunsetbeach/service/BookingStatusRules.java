package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.BookingStatusInput;
import com.sunsetbeach.model.OccupancyStatus;
import java.math.BigDecimal;

/**
 * The rules and wording of a booking status change that need no repository: when a cancellation is
 * refused, what a breakfast figure may be, how notes are trimmed, how a party is written in the history.
 * Pure and stateless - {@link BookingService#updateStatus} owns the transaction and calls these inside it.
 */
final class BookingStatusRules {

    private BookingStatusRules() {
    }

    /**
     * The staff-given reason for a cancellation, trimmed, or null when this change isn't into
     * {@code CANCELLED} or none was given. Stored on the booking (shown to CASHIER+) and repeated
     * in the audit entry (see {@code BookingStatusInput.cancellationReason}); free text, so it is
     * capped at the spec's 500 characters by Bean Validation before it gets here.
     */
    static String cancellationReason(BookingStatusInput input, BookingStatus newStatus) {
        if (newStatus != BookingStatus.CANCELLED || input.getCancellationReason() == null || !input.getCancellationReason().isPresent()) {
            return null;
        }
        String reason = input.getCancellationReason().get();
        return reason == null || reason.isBlank() ? null : reason.trim();
    }

    /**
     * A guest who has arrived is not cancelled: once {@code CHECKED_IN} the stay is shortened and
     * the guest checked out, and once {@code CHECKED_OUT} it happened. Allowing it would drop the
     * room revenue and the folio of a stay that was lived, and (for a cancelled booking) release
     * a room that has a guest in it. Only a real change into {@code CANCELLED} is refused -
     * re-sending it to a booking that is already cancelled is a no-op, as it always was.
     */
    static void requireNotArrivedToCancel(BookingEntity booking, BookingStatus requested) {
        if (requested != BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.CANCELLED) {
            return;
        }
        if (booking.getOccupancyStatus() == OccupancyStatus.CHECKED_IN) {
            throw new ConflictException("This guest is checked in, so the booking can't be cancelled. Check the guest out (shortening the stay if they leave early) instead.");
        }
        if (booking.getOccupancyStatus() == OccupancyStatus.CHECKED_OUT) {
            throw new ConflictException("This guest has already checked out, so the booking can't be cancelled.");
        }
    }

    /**
     * A cancelled booking stays cancelled. Its room went back on sale at the cancellation and may
     * have been sold since; moving the status back would occupy it again without the availability
     * check that creating a booking runs, and double-book it. The way back is a new booking.
     * Re-sending {@code CANCELLED} (with a note, say) is not a change and stays allowed.
     */
    static void requireNotReinstated(BookingEntity booking, BookingStatus requested) {
        if (booking.getStatus() == BookingStatus.CANCELLED && requested != BookingStatus.CANCELLED) {
            throw new ConflictException("This booking is cancelled and can't be reinstated - its room may have been sold since. Create a new booking instead.");
        }
    }

    /** 0 guests is the same as none; more than 0 needs a rate, and no more than the party. */
    static void requireValidBreakfast(BookingEntity booking, boolean guestsSent) {
        Integer guests = booking.getBreakfastGuests();
        if (guests != null && guests > 0 && booking.getBreakfastRate() == null) {
            throw ValidationException.field("breakfastRate", "A breakfast rate is required when there are breakfast guests");
        }
        if (guestsSent && guests != null && guests > booking.getAdults() + booking.getChildren()) {
            throw ValidationException.field("breakfastGuests", "More breakfast guests than the party (" + (booking.getAdults() + booking.getChildren()) + ")");
        }
    }

    static String breakfastText(Integer guests, Integer rate) {
        if (guests == null || guests == 0) {
            return "none";
        }
        return guests + (guests == 1 ? " guest" : " guests") + " at " + PriceFormat.baht(BigDecimal.valueOf(rate == null ? 0 : rate)) + " per night";
    }

    static String partySize(int adults, int children) {
        return adults + (adults == 1 ? " adult" : " adults") + ", " + children + (children == 1 ? " child" : " children");
    }

    /** Staff notes: trimmed, blank = none (null), more than {@link BookingService#MAX_NOTES_LENGTH} characters is a 400 on {@code notes}. */
    static String normalizeNotes(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > BookingService.MAX_NOTES_LENGTH) {
            throw ValidationException.field("notes", "Notes can be at most " + BookingService.MAX_NOTES_LENGTH + " characters");
        }
        return trimmed;
    }

    static String trimmedOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
