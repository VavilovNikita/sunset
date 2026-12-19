package com.sunsetbeach.service;

import com.sunsetbeach.entity.SpaAppointmentEntity;
import java.time.LocalDateTime;

/**
 * When a spa appointment starts, ends and is under way, for {@link OrderService}'s auto-link of an
 * order to the appointment it bills. Pure - the link itself is written inside the order's transaction.
 */
final class SpaAppointmentTiming {

    private SpaAppointmentTiming() {
    }

    static LocalDateTime startOf(SpaAppointmentEntity appointment) {
        return LocalDateTime.of(appointment.getDate(), appointment.getStartTime());
    }

    static LocalDateTime endOf(SpaAppointmentEntity appointment) {
        return startOf(appointment).plusMinutes(appointment.getDurationMinutes());
    }

    static boolean isDuring(SpaAppointmentEntity appointment, LocalDateTime moment) {
        return !moment.isBefore(startOf(appointment)) && moment.isBefore(endOf(appointment));
    }
}
