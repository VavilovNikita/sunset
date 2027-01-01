package com.sunsetbeach.support;

import com.sunsetbeach.entity.SpaAppointmentEntity;
import com.sunsetbeach.model.SpaAppointment;
import com.sunsetbeach.model.SpaAppointmentStatus;
import com.sunsetbeach.repository.SpaAppointmentRepository;
import com.sunsetbeach.service.SpaAppointmentService;
import java.time.LocalDate;

/**
 * An appointment of a far-off day already in an end state, for tests about what follows from that state. The service
 * refuses "completed" and "no-show" before the start time has come, so the state is written straight to the row.
 */
public final class SpaMarks {

    private SpaMarks() {}

    public static SpaAppointment mark(
            SpaAppointmentRepository repository, SpaAppointmentService service, SpaAppointment appointment, SpaAppointmentStatus status) {
        SpaAppointmentEntity entity = repository.findById(appointment.getId()).orElseThrow();
        entity.setStatus(status);
        repository.saveAndFlush(entity);
        return service.getSchedule(LocalDate.parse(appointment.getDate())).getAppointments().stream()
                .filter(a -> a.getId().equals(appointment.getId())).findFirst().orElseThrow();
    }
}
