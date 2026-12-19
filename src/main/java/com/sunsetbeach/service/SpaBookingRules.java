package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.TableEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.JobFunction;
import com.sunsetbeach.model.Table;
import com.sunsetbeach.model.Zone;
import java.time.LocalDate;
import java.util.Arrays;

/**
 * Who and what the spa may book: an active therapist, a spa-zone table, a booking the spa can serve
 * on the date. Pure checks on rows {@link SpaAppointmentService} has already loaded - it owns the
 * transaction (create and reschedule share these).
 */
final class SpaBookingRules {

    private SpaBookingRules() {
    }

    /**
     * A therapist is an active account holding the {@code THERAPIST} job function - the same test
     * {@link #listTherapists} uses to offer people in the picker, enforced here on the server so a
     * stale screen, an old link or a direct API call can't book someone who isn't one.
     */
    static void requireTherapist(UserEntity therapist) {
        if (!therapist.isActive()) {
            throw new BadRequestException(therapist.getName() + "'s account is deactivated, so they can't be booked for a treatment.");
        }
        if (!Arrays.asList(therapist.getJobFunctions()).contains(JobFunction.THERAPIST.getValue())) {
            throw new BadRequestException(therapist.getName() + " is not a therapist (the Therapist job function is not set on their account).");
        }
    }

    /** A treatment happens in the spa zone; a restaurant table has no business on the spa grid. */
    static void requireSpaTable(TableEntity table) {
        if (table.getZone() != Zone.SPA) {
            throw new BadRequestException("Table " + table.getLabel() + " is not a spa table - treatments can only be booked on tables in the SPA zone.");
        }
    }

    /**
     * Whom the spa can serve on {@code date}. A guest who has left, a cancelled booking and a
     * no-show can't be booked (409 - the booking is in the wrong state). Everyone else - in the
     * house or not yet arrived, whatever the booking's status ({@code NEW}/{@code CONFIRMED}/
     * {@code PAID}) - can be booked only on a day of the stay they actually hold, both ends
     * included, since the guest is still here on the departure day (400 - the date is wrong). A
     * checked-in guest is held to it too: a treatment after their checkout date would outlive the
     * stay (and a shortened stay cancels the ones that fall outside it), so the stay is extended
     * first.
     */
    static void requireServable(BookingEntity booking, LocalDate date) {
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ConflictException(booking.getGuestName() + "'s booking is cancelled, so no treatment can be booked for it.");
        }
        switch (booking.getOccupancyStatus()) {
            case CHECKED_OUT -> throw new ConflictException(booking.getGuestName() + " has already checked out, so no treatment can be booked for this booking.");
            case NO_SHOW -> throw new ConflictException(booking.getGuestName() + " was marked as a no-show, so no treatment can be booked for this booking.");
            case CHECKED_IN, EXPECTED -> {
                if (date.isBefore(booking.getCheckIn()) || date.isAfter(booking.getCheckOut())) {
                    throw new BadRequestException(booking.getGuestName() + "'s stay is " + DateText.date(booking.getCheckIn()) + " to " + DateText.date(booking.getCheckOut())
                            + ", which doesn't include " + DateText.date(date) + " - pick a date within the stay.");
                }
            }
        }
    }
}
