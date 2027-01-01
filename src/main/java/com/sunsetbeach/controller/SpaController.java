package com.sunsetbeach.controller;

import com.sunsetbeach.api.SpaApi;
import com.sunsetbeach.error.ForbiddenException;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.SpaAppointment;
import com.sunsetbeach.model.SpaAppointmentCreateInput;
import com.sunsetbeach.model.SpaAppointmentResult;
import com.sunsetbeach.model.SpaAppointmentScheduleInput;
import com.sunsetbeach.model.SpaAppointmentStatus;
import com.sunsetbeach.model.SpaAppointmentStatusUpdateInput;
import com.sunsetbeach.model.SpaAppointmentTreatmentCreateInput;
import com.sunsetbeach.model.SpaMap;
import com.sunsetbeach.model.SpaSchedule;
import com.sunsetbeach.model.SpaTherapist;
import com.sunsetbeach.model.SwapSpaAppointmentTableInput;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.service.SpaAppointmentService;
import com.sunsetbeach.service.SpaMapService;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class SpaController implements SpaApi {

    private final SpaAppointmentService spaAppointmentService;
    private final SpaMapService spaMapService;

    public SpaController(SpaAppointmentService spaAppointmentService, SpaMapService spaMapService) {
        this.spaAppointmentService = spaAppointmentService;
        this.spaMapService = spaMapService;
    }

    @Override
    public ResponseEntity<SpaSchedule> getSpaSchedule(String date) {
        return ResponseEntity.ok(spaAppointmentService.getSchedule(LocalDate.parse(date)));
    }

    @Override
    public ResponseEntity<List<SpaTherapist>> listSpaTherapists() {
        return ResponseEntity.ok(spaAppointmentService.listTherapists());
    }

    @Override
    public ResponseEntity<SpaAppointmentResult> createSpaAppointment(SpaAppointmentCreateInput spaAppointmentCreateInput) {
        return ResponseEntity.status(HttpStatus.CREATED).body(spaAppointmentService.create(spaAppointmentCreateInput, callerId()));
    }

    @Override
    public ResponseEntity<SpaAppointment> updateSpaAppointmentStatus(String id, SpaAppointmentStatusUpdateInput spaAppointmentStatusUpdateInput) {
        if (spaAppointmentStatusUpdateInput.getStatus() == SpaAppointmentStatus.BOOKED) {
            requireMayReturnToBooked();
            return ResponseEntity.ok(spaAppointmentService.returnToBooked(id));
        }
        return ResponseEntity.ok(spaAppointmentService.updateStatus(id, spaAppointmentStatusUpdateInput, callerId()));
    }

    @Override
    public ResponseEntity<SpaAppointment> updateSpaAppointmentSchedule(String id, SpaAppointmentScheduleInput spaAppointmentScheduleInput) {
        return ResponseEntity.ok(spaAppointmentService.updateSchedule(id, spaAppointmentScheduleInput, callerId()));
    }

    @Override
    public ResponseEntity<SpaAppointment> addSpaAppointmentTreatment(String id, SpaAppointmentTreatmentCreateInput spaAppointmentTreatmentCreateInput) {
        return ResponseEntity.status(HttpStatus.CREATED).body(spaAppointmentService.addTreatment(id, spaAppointmentTreatmentCreateInput, callerId()));
    }

    @Override
    public ResponseEntity<SpaAppointment> removeSpaAppointmentTreatment(String id, String treatmentId) {
        return ResponseEntity.ok(spaAppointmentService.removeTreatment(id, treatmentId, callerId()));
    }

    @Override
    public ResponseEntity<SpaAppointment> billMissingSpaTreatments(String id) {
        return ResponseEntity.ok(spaAppointmentService.billMissingTreatments(id, callerId()));
    }

    @Override
    public ResponseEntity<SpaAppointment> swapSpaAppointmentTable(String id, SwapSpaAppointmentTableInput swapSpaAppointmentTableInput) {
        return ResponseEntity.ok(spaAppointmentService.swapTables(id, swapSpaAppointmentTableInput, callerId()));
    }

    @Override
    public ResponseEntity<SpaMap> getSpaMap() {
        return ResponseEntity.ok(spaMapService.get());
    }

    @Override
    public ResponseEntity<Resource> getSpaMapImage() {
        Resource resource = spaMapService.resolveImage();
        MediaType contentType = MediaTypeFactory.getMediaType(resource).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok()
                .contentType(contentType)
                // Same reasoning as PropertyMapController#getPropertyMapImage - short-lived, not
                // immutable: this URL has no filename in it, so the same URL legitimately serves
                // different bytes after a manager replaces the plan. The frontend appends
                // ?v=<imageUpdatedAt> to force a fresh fetch on replacement.
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate())
                .body(resource);
    }

    @Override
    public ResponseEntity<SpaMap> uploadSpaMapImage(MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(spaMapService.uploadImage(file));
    }

    /** Undoing a completed or no-show mark is MANAGER+ - the one line to change to open it to CASHIER. */
    private static void requireMayReturnToBooked() {
        Role role = ((StaffPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).role();
        if (role != Role.MANAGER && role != Role.ADMIN) {
            throw new ForbiddenException("Only a manager can put an appointment back to booked.");
        }
    }

    private static String callerId() {
        return ((StaffPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).id();
    }
}
