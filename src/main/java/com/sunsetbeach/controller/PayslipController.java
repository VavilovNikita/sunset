package com.sunsetbeach.controller;

import com.sunsetbeach.api.PayslipsApi;
import com.sunsetbeach.model.OkTrue;
import com.sunsetbeach.model.Payslip;
import com.sunsetbeach.model.PayslipCreateInput;
import com.sunsetbeach.model.PayslipIssueAllInput;
import com.sunsetbeach.model.PayslipIssueAllResult;
import com.sunsetbeach.model.PayslipPrepareInput;
import com.sunsetbeach.model.PayslipProfile;
import com.sunsetbeach.model.PayslipProfileInput;
import com.sunsetbeach.model.PayslipProfileOverview;
import com.sunsetbeach.model.PayslipSaveAsProfileInput;
import com.sunsetbeach.model.PayslipPrepareResult;
import com.sunsetbeach.model.PayslipSummary;
import com.sunsetbeach.model.PayslipUpdateInput;
import com.sunsetbeach.model.PayslipVoidInput;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.service.PayslipProfileService;
import com.sunsetbeach.service.PayslipService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

/** The route is ADMIN or the HR job function ({@code SecurityConfig}); the service holds the rules. */
@RestController
public class PayslipController implements PayslipsApi {

    private final PayslipService service;
    private final PayslipProfileService profileService;

    public PayslipController(PayslipService service, PayslipProfileService profileService) {
        this.service = service;
        this.profileService = profileService;
    }

    private static String callerId() {
        return ((StaffPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).id();
    }

    @Override
    public ResponseEntity<List<PayslipSummary>> listPayslips(String period, String employeeUserId) {
        return ResponseEntity.ok(service.list(period, employeeUserId));
    }

    @Override
    public ResponseEntity<Payslip> getPayslip(String id) {
        return ResponseEntity.ok(service.get(id));
    }

    @Override
    public ResponseEntity<Payslip> createPayslip(PayslipCreateInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(input.getEmployeeUserId(), input.getPeriod(), callerId()));
    }

    @Override
    public ResponseEntity<PayslipPrepareResult> preparePayslips(PayslipPrepareInput input) {
        return ResponseEntity.ok(service.prepare(input.getPeriod(), callerId()));
    }

    @Override
    public ResponseEntity<Payslip> updatePayslip(String id, PayslipUpdateInput input) {
        return ResponseEntity.ok(service.update(id, input, callerId()));
    }

    @Override
    public ResponseEntity<OkTrue> deletePayslip(String id) {
        service.delete(id);
        return ResponseEntity.ok(new OkTrue(true));
    }

    @Override
    public ResponseEntity<Payslip> issuePayslip(String id) {
        return ResponseEntity.ok(service.issue(id, callerId()));
    }

    @Override
    public ResponseEntity<PayslipIssueAllResult> issueAllPayslips(PayslipIssueAllInput input) {
        return ResponseEntity.ok(service.issueAll(input.getPeriod(), input.getExpectedDrafts(), callerId()));
    }

    @Override
    public ResponseEntity<Payslip> voidPayslip(String id, PayslipVoidInput input) {
        return ResponseEntity.ok(service.voidSlip(id, input.getReason(), callerId()));
    }

    @Override
    public ResponseEntity<Payslip> correctPayslip(String id, PayslipVoidInput input) {
        return ResponseEntity.ok(service.correct(id, input.getReason(), callerId()));
    }

    @Override
    public ResponseEntity<PayslipProfileOverview> listPayslipProfiles() {
        return ResponseEntity.ok(profileService.overview());
    }

    @Override
    public ResponseEntity<PayslipProfile> updatePayslipProfile(String employeeUserId, PayslipProfileInput input) {
        return ResponseEntity.ok(profileService.update(employeeUserId, input, callerId()));
    }

    @Override
    public ResponseEntity<PayslipProfile> savePayslipAsProfile(String id, PayslipSaveAsProfileInput input) {
        return ResponseEntity.ok(profileService.saveAsProfile(id, input, callerId()));
    }
}
