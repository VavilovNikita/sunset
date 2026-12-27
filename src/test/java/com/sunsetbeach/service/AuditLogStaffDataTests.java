package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.entity.AuditLogEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.StaffPrincipal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * The history must not hand a MANAGER what the staff screens refuse them (owner's decision, 21 December 2026):
 * attendance, pay, sick leave, payslips and shift requests are in it for an ADMIN only.
 */
class AuditLogStaffDataTests extends NotificationTestBase {

    /** What an action about staff data is called; a new one that matches must be classified. */
    private static final Pattern STAFF_DATA =
            Pattern.compile("ATTENDANCE|PAYSLIP|PAY_RATE|MEDICAL|CERTIFICATE|SHIFT_CHANGE|VACATION|PATTERN|COVERAGE|ACTUALS|OVERTIME|ENROLLMENT");

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    private final String marker = "staff-data-" + UUID.randomUUID();
    private final List<AuditLogEntity> rows = new ArrayList<>();
    private UserEntity admin;
    private UserEntity manager;
    private UserEntity hrManager;

    @BeforeEach
    void entries() {
        admin = user("Ada Admin", Role.ADMIN);
        manager = user("Mia Manager", Role.MANAGER);
        hrManager = user("Harriet", Role.MANAGER, "HR");
        AuditLogService.ADMIN_ONLY_ACTIONS.forEach(this::entry);
        entry(AuditAction.USER_ROLE_CHANGED);
        entry(AuditAction.ROSTER_ENTRY_MOVED);
    }

    @AfterEach
    void removeEntries() {
        auditLogRepository.deleteAll(rows);
    }

    private void entry(AuditAction action) {
        AuditLogEntity e = new AuditLogEntity();
        e.setActorUserId(admin.getId());
        e.setActorEmail("ada@test.local");
        e.setActorRole(Role.ADMIN);
        e.setAction(action);
        e.setEntityType(AuditEntityType.USER);
        e.setEntityId(marker);
        e.setSummary("Entry " + action);
        rows.add(auditLogRepository.saveAndFlush(e));
    }

    private ResultActions history(UserEntity who, String filter) throws Exception {
        return mockMvc.perform(get("/audit-log?entityType=USER&entityId=" + marker + "&pageSize=200" + filter)
                        .header("Authorization", "Bearer " + jwtService.issue(new StaffPrincipal(who.getId(), who.getEmail(), who.getRole()))))
                .andExpect(status().isOk());
    }

    @Test
    void anAdministratorSeesEverything_aManagerOnlyWhatIsNotStaffData() throws Exception {
        history(admin, "").andExpect(jsonPath("$.totalCount").value(rows.size()));
        for (UserEntity who : List.of(manager, hrManager)) {
            history(who, "")
                    .andExpect(jsonPath("$.totalCount").value(2))
                    .andExpect(jsonPath("$.items.length()").value(2))
                    .andExpect(jsonPath("$.items[?(@.action == 'USER_ROLE_CHANGED')]").exists())
                    .andExpect(jsonPath("$.items[?(@.action == 'ROSTER_ENTRY_MOVED')]").exists());
        }
    }

    @Test
    void askingForAStaffActionByName_givesAManagerNothing() throws Exception {
        for (AuditAction action : AuditLogService.ADMIN_ONLY_ACTIONS) {
            history(manager, "&action=" + action).andExpect(jsonPath("$.totalCount").value(0)).andExpect(jsonPath("$.items").isEmpty());
            history(admin, "&action=" + action).andExpect(jsonPath("$.totalCount").value(1));
        }
    }

    @Test
    void everyActionNamedAfterStaffData_isAdminOnly() {
        for (AuditAction action : AuditAction.values()) {
            if (STAFF_DATA.matcher(action.name()).find()) {
                assertThat(AuditLogService.ADMIN_ONLY_ACTIONS).as("a manager would read " + action + " in the history").contains(action);
            }
        }
    }
}
