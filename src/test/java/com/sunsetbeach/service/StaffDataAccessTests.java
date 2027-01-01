package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.entity.RosterEntryEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.ShiftCode;
import com.sunsetbeach.model.ShiftCodeCreateInput;
import com.sunsetbeach.model.ShiftCodeKind;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.StaffPrincipal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Over real HTTP: attendance, what follows from it, pay rates and sick leave are ADMIN's and the HR job function's
 * (owner's decision, 21 December 2026); a MANAGER works with the schedule only.
 */
class StaffDataAccessTests extends NotificationTestBase {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    private UserEntity admin;
    private UserEntity manager;
    private UserEntity hr;
    private UserEntity hrManager;
    private UserEntity employee;
    private UserEntity colleague;
    private ShiftCode worked;
    private ShiftCode mc;

    @BeforeEach
    void people() {
        admin = user("Ada Admin", Role.ADMIN);
        manager = user("Mia Manager", Role.MANAGER);
        hr = user("Hana HR", Role.WAITER, "HR");
        employee = user("Eve Employee", Role.WAITER);
        colleague = user("Cole Colleague", Role.WAITER);
        worked = shiftCode("09:00", "18:00", manager);
        mc = shiftCodeService.create(
                new ShiftCodeCreateInput("MC" + UUID.randomUUID().toString().substring(0, 5), ShiftCodeKind.ABSENCE, false, true, "2020-01-01")
                        .requiresCertificate(true),
                manager.getId());
        shiftCodeIds.add(mc.getId());
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, UserEntity who) {
        return request.header("Authorization", "Bearer " + jwtService.issue(new StaffPrincipal(who.getId(), who.getEmail(), who.getRole())));
    }

    private int send(MockHttpServletRequestBuilder request, UserEntity who) throws Exception {
        return mockMvc.perform(as(request.contentType(MediaType.APPLICATION_JSON), who)).andReturn().getResponse().getStatus();
    }

    private List<String> adminOrHrReads() {
        String id = employee.getId();
        return List.of(
                "/attendance/summary?employeeUserId=" + id + "&year=2033&month=5",
                "/attendance?employeeUserId=" + id + "&from=2033-05-01&to=2033-05-31",
                "/attendance?employeeUserId=" + id + "&from=2033-05-01&to=2033-05-31&includeVoided=true",
                "/attendance/today",
                "/attendance/terminal-health",
                "/roster/actuals-export?year=2033&month=5",
                "/employee-pay-rates?employeeUserId=" + id,
                "/employee-patterns",
                "/staff-area-coverage-rules",
                "/medical-certificates",
                "/shift-change-requests",
                "/shift-change-requests/deciders");
    }

    private List<MockHttpServletRequestBuilder> adminOnly() {
        String id = employee.getId();
        return List.of(
                put("/attendance/day").content("{}"),
                post("/attendance").content("{}"),
                get("/attendance/server-time"),
                get("/attendance/devices"),
                post("/attendance/devices").content("{}"),
                patch("/attendance/devices/nope").content("{}"),
                delete("/attendance/devices/nope"),
                post("/attendance/devices/nope/resync"),
                get("/notifications/log"),
                put("/employee-patterns/" + id).content("{}"),
                put("/staff-area-coverage-rules/KITCHEN").content("{}"),
                post("/employee-pay-rates").content("{}"));
    }

    @Test
    void whatAdminAndHrRead_aManagerIsRefused() throws Exception {
        for (String url : adminOrHrReads()) {
            assertThat(send(get(url), manager)).as("manager " + url).isEqualTo(403);
            assertThat(send(get(url), admin)).as("admin " + url).isEqualTo(200);
            assertThat(send(get(url), hr)).as("HR " + url).isEqualTo(200);
        }
    }

    @Test
    void whatOnlyAdminDoes_aManagerAndTheHrDirectorAreRefused() throws Exception {
        hrManager = user("Harriet", Role.MANAGER, "HR");
        for (UserEntity refused : List.of(manager, hr, hrManager)) {
            for (MockHttpServletRequestBuilder request : adminOnly()) {
                assertThat(send(request, refused)).as(refused.getName() + " " + request.buildRequest(null).getRequestURI()).isEqualTo(403);
            }
        }
        for (MockHttpServletRequestBuilder request : adminOnly()) {
            assertThat(send(request, admin)).as("admin " + request.buildRequest(null).getRequestURI()).isNotEqualTo(403);
        }
    }

    @Test
    void aManagerStillLinksTelegram_andWorksWithTheScheduleOnly() throws Exception {
        for (String url : List.of("/notifications/status", "/notifications/staff", "/roster?year=2033&month=5", "/roster/employees", "/shift-codes")) {
            assertThat(send(get(url), manager)).as(url).isEqualTo(200);
        }
        assertThat(send(post("/notifications/links/code").content("{\"userId\":\"" + employee.getId() + "\"}"), manager)).isNotEqualTo(403);
        mockMvc.perform(as(get("/roster?year=2033&month=5"), manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coverageWarnings").doesNotExist());
        mockMvc.perform(as(get("/roster?year=2033&month=5"), hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coverageWarnings").isArray());
    }

    @Test
    void onlyAnAdministratorSaysWhetherACodeNeedsACertificate() throws Exception {
        hrManager = user("Harriet", Role.MANAGER, "HR");
        String url = "/shift-codes/" + mc.getId() + "/requires-certificate";
        for (UserEntity refused : List.of(manager, hr, hrManager)) {
            assertThat(send(patch(url).content("{\"requiresCertificate\":false}"), refused)).as(refused.getName()).isEqualTo(403);
        }
        for (UserEntity refused : List.of(manager, hrManager)) {
            assertThat(send(post("/shift-codes/" + mc.getId() + "/versions")
                    .content("{\"kind\":\"ABSENCE\",\"countsAsWorked\":false,\"isPaid\":true,\"requiresCertificate\":false}"), refused))
                    .as(refused.getName() + " new version").isEqualTo(403);
        }
        assertThat(send(patch(url).content("{\"requiresCertificate\":false}"), admin)).isEqualTo(200);
        assertThat(send(patch(url).content("{\"requiresCertificate\":true}"), admin)).isEqualTo(200);
    }

    @Test
    void sickLeaveCannotBeMadeOrMovedAroundThroughTheGrid() throws Exception {
        roster(employee, worked, manager);
        RosterEntryEntity shift = rosterEntryRepository.findByEmployeeUserIdAndDate(employee.getId(), TODAY).orElseThrow();
        roster(colleague, mc, manager);
        RosterEntryEntity sickDay = rosterEntryRepository.findByEmployeeUserIdAndDate(colleague.getId(), TODAY).orElseThrow();
        String sick = "/roster/entries/" + sickDay.getId();
        String free = TODAY.plusDays(1).toString();

        for (MockHttpServletRequestBuilder request : List.of(
                post("/roster/entries").content("{\"employeeUserId\":\"" + employee.getId() + "\",\"date\":\"" + free + "\",\"shiftCodeId\":\"" + mc.getId() + "\"}"),
                patch(sick + "/date").content("{\"date\":\"" + free + "\"}"),
                patch(sick + "/employee").content("{\"employeeUserId\":\"" + manager.getId() + "\"}"),
                post(sick + "/swap").content("{\"otherEntryId\":\"" + shift.getId() + "\"}"),
                post("/roster/entries/" + shift.getId() + "/swap").content("{\"otherEntryId\":\"" + sickDay.getId() + "\"}"),
                delete(sick),
                patch("/shift-codes/" + mc.getId() + "/requires-certificate").content("{\"requiresCertificate\":false}"),
                // A new version that drops the flag would turn sick leave into a code a manager may assign.
                post("/shift-codes/" + mc.getId() + "/versions")
                        .content("{\"kind\":\"ABSENCE\",\"countsAsWorked\":false,\"isPaid\":true,\"requiresCertificate\":false}"))) {
            assertThat(send(request, manager)).as(request.buildRequest(null).getRequestURI()).isEqualTo(403);
        }

        for (UserEntity allowed : List.of(user("Harriet", Role.MANAGER, "HR"), admin)) {
            assertThat(send(patch(sick + "/date").content("{\"date\":\"" + free + "\"}"), allowed)).isEqualTo(200);
            assertThat(send(patch(sick + "/date").content("{\"date\":\"" + TODAY + "\"}"), allowed)).isEqualTo(200);
            assertThat(send(patch(sick + "/employee").content("{\"employeeUserId\":\"" + manager.getId() + "\"}"), allowed)).isEqualTo(200);
            assertThat(send(patch(sick + "/employee").content("{\"employeeUserId\":\"" + colleague.getId() + "\"}"), allowed)).isEqualTo(200);
        }
        assertThat(send(delete(sick), admin)).isEqualTo(200);
        assertThat(send(delete("/roster/entries/" + shift.getId()), manager)).isEqualTo(200);
    }
}
