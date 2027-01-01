package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import com.sunsetbeach.entity.PayslipEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.PayslipIssueAllResult;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.repository.PayslipLineRepository;
import com.sunsetbeach.repository.PayslipRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** "Issue all drafts": one that can't be issued is named and does not take the others with it. */
class PayslipIssueAllTests extends NotificationTestBase {

    private static final String MONTH = "2026-05";

    @Autowired private PayslipService service;
    @Autowired private PayslipRepository payslipRepository;
    @Autowired private PayslipLineRepository lineRepository;
    @MockitoSpyBean private AuditLogService auditLogService;

    @AfterEach
    void removePayslips() {
        payslipRepository.findAll().stream().filter(p -> userIds.contains(p.getEmployeeUserId())).forEach(p -> {
            lineRepository.deleteAll(lineRepository.findByPayslipId(p.getId()));
            payslipRepository.deleteById(p.getId());
        });
        auditLogRepository.deleteAll(auditLogRepository.findAll().stream().filter(a -> userIds.contains(a.getActorUserId())).toList());
    }

    private String status(String id) {
        return payslipRepository.findById(id).orElseThrow().getStatus();
    }

    @Test
    void issuesEveryDraft_listsTheOneThatFails_andRefusesAnotherNumberThanConfirmed() {
        UserEntity hr = user("Hana HR", Role.STAFF, "HR");
        actAs(hr);
        String first = service.create(user("Ann", Role.WAITER).getId(), MONTH, hr.getId()).getId();
        String bad = service.create(user("Bob", Role.WAITER).getId(), MONTH, hr.getId()).getId();
        String last = service.create(user("Cat", Role.WAITER).getId(), MONTH, hr.getId()).getId();
        String done = service.create(user("Dan", Role.WAITER).getId(), MONTH, hr.getId()).getId();
        service.issue(done, hr.getId());

        assertThatThrownBy(() -> service.issueAll(MONTH, 2, hr.getId())).isInstanceOf(ConflictException.class).hasMessageContaining("there are 3 now, not 2");
        assertThat(status(first)).isEqualTo(PayslipEntity.DRAFT);

        doThrow(new ConflictException("Only a draft can be issued.")).when(auditLogService).record(eq(AuditAction.PAYSLIP_ISSUED), any(), eq(bad), any());
        PayslipIssueAllResult result = service.issueAll(MONTH, 3, hr.getId());

        assertThat(result.getIssuedCount()).isEqualTo(2);
        assertThat(result.getFailed()).singleElement().satisfies(f -> {
            assertThat(f.getEmployeeName()).isEqualTo("Bob");
            assertThat(f.getReason()).isEqualTo("Only a draft can be issued.");
        });
        assertThat(status(first)).isEqualTo(PayslipEntity.ISSUED);
        assertThat(status(bad)).as("rolled back by itself").isEqualTo(PayslipEntity.DRAFT);
        assertThat(status(last)).isEqualTo(PayslipEntity.ISSUED);
        assertThat(auditLogRepository.findAll().stream().filter(a -> a.getAction() == AuditAction.PAYSLIP_ISSUED && hr.getId().equals(a.getActorUserId()))).hasSize(3);
    }
}
