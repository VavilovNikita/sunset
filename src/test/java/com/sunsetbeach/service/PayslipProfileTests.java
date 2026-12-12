package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.sunsetbeach.entity.EmployeePayrollProfileEntity;
import com.sunsetbeach.entity.PayslipEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.repository.EmployeePayrollProfileRepository;
import com.sunsetbeach.repository.EmployeePayrollStandardLineRepository;
import com.sunsetbeach.repository.PayslipLineRepository;
import com.sunsetbeach.repository.PayslipRepository;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.StaffPrincipal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * The payroll profile through the real filter chain: the tests that would catch a wrong prefill (profile against
 * previous slip against user record, amounts replaced and the rest zeroed), a slip already made being altered, a
 * manager reading salary defaults, or an amount in the audit log. Shares the payslip tests' fixed clock (May 2033).
 */
class PayslipProfileTests extends NotificationTestBase {

    private static final String THIS_MONTH = "2033-05";
    private static final String LAST_MONTH = "2033-04";
    private static final String TWO_BACK = "2033-03";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PayslipRepository payslipRepository;
    @Autowired private PayslipLineRepository payslipLineRepository;
    @Autowired private EmployeePayrollProfileRepository profileRepository;
    @Autowired private EmployeePayrollStandardLineRepository standardLineRepository;

    private UserEntity admin;
    private UserEntity manager;
    private UserEntity hr;
    private UserEntity employee;
    private JsonNode originalTemplate;

    @BeforeEach
    void people() {
        admin = user("Ada Admin", Role.ADMIN);
        manager = user("Mia Manager", Role.MANAGER);
        hr = user("Hana HR", Role.WAITER, "HR");
        employee = user("Eve Employee", Role.WAITER);
        originalTemplate = null;
    }

    @AfterEach
    void removeProfilesAndPayslips() throws Exception {
        for (PayslipEntity p : payslipRepository.findAll()) {
            if (userIds.contains(p.getEmployeeUserId())) {
                payslipLineRepository.deleteAll(payslipLineRepository.findByPayslipId(p.getId()));
                payslipRepository.deleteById(p.getId());
            }
        }
        for (EmployeePayrollProfileEntity profile : profileRepository.findAll()) {
            if (userIds.contains(profile.getEmployeeUserId())) {
                standardLineRepository.deleteAll(standardLineRepository.findByProfileId(profile.getId()));
                profileRepository.delete(profile);
            }
        }
        if (originalTemplate != null) {
            ObjectNode restore = (ObjectNode) originalTemplate.deepCopy();
            restore.remove("updatedAt");
            send(put("/settings/payslip").contentType(MediaType.APPLICATION_JSON).content(restore.toString()), admin);
        }
        auditLogRepository.deleteAll(auditLogRepository.findAll().stream().filter(a -> userIds.contains(a.getActorUserId())).toList());
    }

    // ---- helpers ----------------------------------------------------------------------------------------

    private MockHttpServletResponse send(AbstractMockHttpServletRequestBuilder<?> request, UserEntity who) throws Exception {
        request.header("Authorization", "Bearer " + jwtService.issue(new StaffPrincipal(who.getId(), who.getEmail(), who.getRole())));
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private JsonNode json(MockHttpServletResponse response) throws Exception {
        return objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode draft(UserEntity forEmployee, String period) throws Exception {
        MockHttpServletResponse response = send(post("/payslips").contentType(MediaType.APPLICATION_JSON)
                .content("{\"employeeUserId\":\"" + forEmployee.getId() + "\",\"period\":\"" + period + "\"}"), hr);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
        return json(response);
    }

    /** The PATCH body that keeps the slip as it is, with these amounts ("SIDE:label" -> text) replaced. */
    private ObjectNode body(JsonNode slip, Map<String, String> amounts) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("employeeName", slip.get("employeeName").asString());
        for (String field : List.of("department", "position", "joinDate", "codeName")) {
            if (slip.hasNonNull(field)) {
                body.put(field, slip.get(field).asString());
            }
        }
        ArrayNode lines = body.putArray("lines");
        for (JsonNode line : slip.get("lines")) {
            ObjectNode l = lines.addObject();
            l.put("id", line.get("id").asString());
            String key = line.get("side").asString() + ":" + line.get("label").asString();
            l.put("amount", amounts.getOrDefault(key, line.get("amount").asString()));
        }
        return body;
    }

    private JsonNode saved(JsonNode slip, ObjectNode body) throws Exception {
        MockHttpServletResponse response = send(patch("/payslips/" + id(slip)).contentType(MediaType.APPLICATION_JSON).content(body.toString()), hr);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json(response);
    }

    private JsonNode saved(JsonNode slip, Map<String, String> amounts) throws Exception {
        return saved(slip, body(slip, amounts));
    }

    private JsonNode issued(JsonNode slip) throws Exception {
        MockHttpServletResponse response = send(post("/payslips/" + id(slip) + "/issue"), hr);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json(response);
    }

    private static String id(JsonNode node) {
        return node.get("id").asString();
    }

    private static String amountOf(JsonNode slip, String side, String label) {
        for (JsonNode line : slip.get("lines")) {
            if (line.get("side").asString().equals(side) && line.get("label").asString().equals(label)) {
                return line.get("amount").asString();
            }
        }
        throw new AssertionError("no line " + side + ":" + label);
    }

    /** A profile body: texts by name, standard amounts as "SIDE:label" -> amount text. */
    private ObjectNode profileBody(Map<String, String> texts, Map<String, String> amounts) {
        ObjectNode body = objectMapper.createObjectNode();
        texts.forEach(body::put);
        ArrayNode lines = body.putArray("standardLines");
        amounts.forEach((key, amount) -> {
            ObjectNode line = lines.addObject();
            line.put("side", key.substring(0, key.indexOf(':')));
            line.put("label", key.substring(key.indexOf(':') + 1));
            line.put("amount", amount);
        });
        return body;
    }

    private MockHttpServletResponse putProfile(UserEntity who, UserEntity forEmployee, ObjectNode body) throws Exception {
        return send(put("/payslips/profiles/" + forEmployee.getId()).contentType(MediaType.APPLICATION_JSON).content(body.toString()), who);
    }

    private JsonNode profile(UserEntity forEmployee, ObjectNode body) throws Exception {
        MockHttpServletResponse response = putProfile(hr, forEmployee, body);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json(response);
    }

    private JsonNode overviewEntry(UserEntity forEmployee) throws Exception {
        JsonNode overview = json(send(get("/payslips/profiles"), hr));
        for (JsonNode entry : overview.get("employees")) {
            if (entry.get("employeeUserId").asString().equals(forEmployee.getId())) {
                return entry;
            }
        }
        return null;
    }

    private MockHttpServletResponse saveAsProfile(UserEntity who, JsonNode slip, String... fixed) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        ArrayNode lines = body.putArray("fixedLines");
        for (String key : fixed) {
            ObjectNode line = lines.addObject();
            line.put("side", key.substring(0, key.indexOf(':')));
            line.put("label", key.substring(key.indexOf(':') + 1));
        }
        return send(post("/payslips/" + id(slip) + "/save-as-profile").contentType(MediaType.APPLICATION_JSON).content(body.toString()), who);
    }

    // ---- prefill ----------------------------------------------------------------------------------------

    @Test
    void textFields_profileBeatsPreviousSlipBeatsUserRecord_fieldByField() throws Exception {
        JsonNode march = draft(employee, TWO_BACK);
        ObjectNode marchBody = body(march, Map.of());
        marchBody.put("department", "F&B Dept.");
        marchBody.put("position", "Waiter");
        marchBody.put("codeName", "Eve");
        marchBody.put("joinDate", "2026-05-01");
        saved(march, marchBody);
        issued(march);

        profile(employee, profileBody(Map.of("displayName", "Mr.Eve Example", "department", "Kitchen Dept."), Map.of()));

        JsonNode may = draft(employee, THIS_MONTH);
        assertThat(may.get("employeeName").asString()).as("profile").isEqualTo("Mr.Eve Example");
        assertThat(may.get("department").asString()).as("profile").isEqualTo("Kitchen Dept.");
        assertThat(may.get("position").asString()).as("not in the profile: previous slip").isEqualTo("Waiter");
        assertThat(may.get("codeName").asString()).as("previous slip").isEqualTo("Eve");
        assertThat(may.get("joinDate").asString()).as("previous slip").isEqualTo("2026-05-01");
        assertThat(may.get("prefilledFrom").asString()).isEqualTo("EMPLOYEE_DEFAULTS");

        // With no slip at all, a field the profile leaves out comes from the user record.
        UserEntity fresh = user("Fay Fresh", Role.WAITER);
        profile(fresh, profileBody(Map.of("position", "Cook"), Map.of()));
        JsonNode first = draft(fresh, THIS_MONTH);
        assertThat(first.get("employeeName").asString()).as("user record").isEqualTo("Fay Fresh");
        assertThat(first.get("position").asString()).isEqualTo("Cook");
        assertThat(first.hasNonNull("codeName")).isFalse();
    }

    @Test
    void standardAmounts_replaceThePreviousSlipsAmounts_andEveryOtherLineStartsAtZero() throws Exception {
        saved(draft(employee, LAST_MONTH), Map.of("INCOME:Salary", "20000", "INCOME:Service Charge", "500", "INCOME:Tip", "100",
                "DEDUCTION:Electricity", "150"));
        profile(employee, profileBody(Map.of(), Map.of("INCOME:Salary", "30000", "DEDUCTION:Staff Meal", "200.5")));

        JsonNode may = draft(employee, THIS_MONTH);
        assertThat(amountOf(may, "INCOME", "Salary")).isEqualTo("30000.00");
        assertThat(amountOf(may, "DEDUCTION", "Staff Meal")).isEqualTo("200.50");
        assertThat(amountOf(may, "INCOME", "Service Charge")).as("variable lines start at 0").isEqualTo("0.00");
        assertThat(amountOf(may, "INCOME", "Tip")).isEqualTo("0.00");
        assertThat(amountOf(may, "DEDUCTION", "Electricity")).as("last month's amount is not carried").isEqualTo("0.00");
        assertThat(may.get("netIncome").asString()).isEqualTo("29799.50");
        assertThat(may.get("lines")).hasSize(14);
        // The same label on the other side is a different line: Social Security income stays 0.
        assertThat(amountOf(may, "INCOME", "Staff Meal")).isEqualTo("0.00");
    }

    @Test
    void aStandardAmountOfZero_isAStandardAmount_soThePreviousSlipsFigureForThatLineIsNotCarried() throws Exception {
        saved(draft(employee, LAST_MONTH), Map.of("INCOME:Salary", "20000", "DEDUCTION:Staff Meal", "750"));
        // The only fixed amount is a 0 - it still counts as "the profile has amounts", so nothing is carried over.
        profile(employee, profileBody(Map.of(), Map.of("DEDUCTION:Staff Meal", "0")));

        JsonNode may = draft(employee, THIS_MONTH);
        assertThat(amountOf(may, "DEDUCTION", "Staff Meal")).as("the fixed 0, not last month's 750").isEqualTo("0.00");
        assertThat(amountOf(may, "INCOME", "Salary")).as("last month's amount is not carried").isEqualTo("0.00");
        assertThat(may.get("prefilledFrom").asString()).isEqualTo("EMPLOYEE_DEFAULTS");
    }

    @Test
    void withoutStandardAmounts_thePreviousSlipsAmountsStillCarry_whateverTheProfileSays() throws Exception {
        saved(draft(employee, LAST_MONTH), Map.of("INCOME:Salary", "20000", "DEDUCTION:Electricity", "150"));
        profile(employee, profileBody(Map.of("position", "Waiter"), Map.of()));

        JsonNode may = draft(employee, THIS_MONTH);
        assertThat(amountOf(may, "INCOME", "Salary")).isEqualTo("20000.00");
        assertThat(amountOf(may, "DEDUCTION", "Electricity")).isEqualTo("150.00");
        assertThat(may.get("position").asString()).isEqualTo("Waiter");

        // No profile at all: today's behaviour, and the source says so.
        UserEntity other = user("Otto Other", Role.WAITER);
        saved(draft(other, LAST_MONTH), Map.of("INCOME:Salary", "11000"));
        JsonNode otherMay = draft(other, THIS_MONTH);
        assertThat(amountOf(otherMay, "INCOME", "Salary")).isEqualTo("11000.00");
        assertThat(otherMay.get("prefilledFrom").asString()).isEqualTo("PREVIOUS_SLIP");
        assertThat(draft(user("Nia New", Role.WAITER), THIS_MONTH).get("prefilledFrom").asString()).isEqualTo("EMPLOYEE_RECORD");
        // The marker is on the create response only.
        assertThat(json(send(get("/payslips/" + id(otherMay)), hr)).hasNonNull("prefilledFrom")).isFalse();
    }

    @Test
    void aStandardAmountWhoseLabelLeftTheTemplate_isIgnored_andShownAsNotInTheTemplate() throws Exception {
        originalTemplate = json(send(get("/settings/payslip"), admin));
        profile(employee, profileBody(Map.of(), Map.of("INCOME:Salary", "30000", "INCOME:Service Charge", "700")));

        ObjectNode changed = (ObjectNode) originalTemplate.deepCopy();
        changed.remove("updatedAt");
        ArrayNode income = (ArrayNode) changed.get("incomeLines");
        for (int i = 0; i < income.size(); i++) {
            if (income.get(i).get("label").asString().equals("Service Charge")) {
                income.remove(i);
                break;
            }
        }
        assertThat(send(put("/settings/payslip").contentType(MediaType.APPLICATION_JSON).content(changed.toString()), admin).getStatus()).isEqualTo(200);

        JsonNode may = draft(employee, THIS_MONTH);
        assertThat(may.get("lines")).hasSize(13);
        assertThat(amountOf(may, "INCOME", "Salary")).isEqualTo("30000.00");
        assertThat(may.get("netIncome").asString()).as("the orphan is not added").isEqualTo("30000.00");

        JsonNode entry = overviewEntry(employee);
        JsonNode orphan = null;
        for (JsonNode line : entry.get("standardLines")) {
            if (line.get("label").asString().equals("Service Charge")) {
                orphan = line;
            }
        }
        assertThat(orphan).isNotNull();
        assertThat(orphan.get("inTemplate").asBoolean()).isFalse();
        assertThat(entry.get("standardLines").get(0).get("label").asString()).as("template order, orphans last").isEqualTo("Salary");
        assertThat(entry.get("standardLines").get(0).get("inTemplate").asBoolean()).isTrue();
    }

    @Test
    void aProfileChange_neverAltersASlipAlreadyMade() throws Exception {
        JsonNode slip = saved(draft(employee, LAST_MONTH), Map.of("INCOME:Salary", "20000"));
        JsonNode issuedSlip = issued(draft(user("Ivy Issued", Role.WAITER), LAST_MONTH));
        JsonNode theDraft = draft(user("Dan Draft", Role.WAITER), THIS_MONTH);

        profile(employee, profileBody(Map.of("displayName", "Changed", "position", "Boss"), Map.of("INCOME:Salary", "99999")));

        JsonNode after = json(send(get("/payslips/" + id(slip)), hr));
        assertThat(after.get("employeeName").asString()).isEqualTo("Eve Employee");
        assertThat(after.hasNonNull("position")).isFalse();
        assertThat(amountOf(after, "INCOME", "Salary")).isEqualTo("20000.00");
        assertThat(json(send(get("/payslips/" + id(issuedSlip)), hr)).get("employeeName").asString()).isEqualTo("Ivy Issued");
        assertThat(json(send(get("/payslips/" + id(theDraft)), hr)).get("netIncome").asString()).isEqualTo("0.00");
    }

    // ---- prepare ----------------------------------------------------------------------------------------

    @Test
    void prepare_alsoCoversEmployeesWithAProfile_onceAndNeverOverwrites() throws Exception {
        UserEntity viaSlip = user("Sam Second", Role.WAITER);
        UserEntity viaProfile = user("Pat Profile", Role.WAITER);
        UserEntity emptyProfile = user("Emma Empty", Role.WAITER);
        UserEntity inactive = user("Gus Gone", Role.WAITER);
        UserEntity nobody = user("Nina Nobody", Role.WAITER);
        saved(draft(viaSlip, LAST_MONTH), Map.of("INCOME:Salary", "22000"));
        profile(viaProfile, profileBody(Map.of("position", "Cook"), Map.of("INCOME:Salary", "18000")));
        // A profile saved with nothing in it is no profile for this purpose.
        assertThat(putProfile(hr, emptyProfile, profileBody(Map.of(), Map.of())).getStatus()).isEqualTo(200);
        profile(inactive, profileBody(Map.of("position", "Cook"), Map.of()));
        inactive.setActive(false);
        userRepository.saveAndFlush(inactive);

        MockHttpServletResponse first = send(post("/payslips/prepare").contentType(MediaType.APPLICATION_JSON)
                .content("{\"period\":\"" + THIS_MONTH + "\"}"), hr);
        assertThat(first.getStatus()).isEqualTo(200);
        JsonNode created = json(first).get("created");
        List<String> names = new java.util.ArrayList<>();
        created.forEach(c -> names.add(c.get("employeeName").asString()));
        assertThat(names).contains("Pat Profile", "Sam Second").doesNotContain("Emma Empty", "Gus Gone", "Nina Nobody");
        JsonNode pats = null;
        for (JsonNode c : created) {
            if (c.get("employeeName").asString().equals("Pat Profile")) {
                pats = c;
            }
        }
        assertThat(pats.get("netIncome").asString()).isEqualTo("18000.00");

        saved(json(send(get("/payslips/" + id(pats)), hr)), Map.of("INCOME:Salary", "18500"));
        JsonNode again = json(send(post("/payslips/prepare").contentType(MediaType.APPLICATION_JSON)
                .content("{\"period\":\"" + THIS_MONTH + "\"}"), hr));
        List<String> againNames = new java.util.ArrayList<>();
        again.get("created").forEach(c -> againNames.add(c.get("employeeName").asString()));
        assertThat(againNames).doesNotContain("Pat Profile", "Sam Second");
        assertThat(json(send(get("/payslips/" + id(pats)), hr)).get("netIncome").asString()).isEqualTo("18500.00");
        assertThat(nobody.getId()).isNotNull();
    }

    // ---- save as profile --------------------------------------------------------------------------------

    @Test
    void saveAsProfile_copiesTheSnapshotFieldsAndOnlyTheMarkedLines() throws Exception {
        JsonNode slip = draft(employee, THIS_MONTH);
        ObjectNode b = body(slip, Map.of("INCOME:Salary", "25000", "INCOME:Service Charge", "800", "INCOME:Tip", "50",
                "DEDUCTION:Social Security", "750"));
        b.put("employeeName", "Mr.Eve Example");
        b.put("department", "F&B Dept.");
        b.put("position", "Waiter");
        b.put("codeName", "Eve");
        b.put("joinDate", "2026-05-01");
        JsonNode edited = saved(slip, b);

        MockHttpServletResponse response = saveAsProfile(hr, edited, "INCOME:Salary", "DEDUCTION:Social Security");
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        JsonNode kept = json(response);
        assertThat(kept.get("hasProfile").asBoolean()).isTrue();
        assertThat(kept.get("displayName").asString()).isEqualTo("Mr.Eve Example");
        assertThat(kept.get("department").asString()).isEqualTo("F&B Dept.");
        assertThat(kept.get("position").asString()).isEqualTo("Waiter");
        assertThat(kept.get("codeName").asString()).isEqualTo("Eve");
        assertThat(kept.get("joinDate").asString()).isEqualTo("2026-05-01");
        assertThat(kept.get("standardLines")).hasSize(2);
        assertThat(kept.get("standardLines").get(0).get("label").asString()).isEqualTo("Salary");
        assertThat(kept.get("standardLines").get(0).get("amount").asString()).isEqualTo("25000.00");
        assertThat(kept.get("standardLines").get(1).get("side").asString()).isEqualTo("DEDUCTION");
        assertThat(kept.get("standardLines").get(1).get("amount").asString()).isEqualTo("750.00");

        // The slip itself is untouched.
        assertThat(amountOf(json(send(get("/payslips/" + id(slip)), hr)), "INCOME", "Service Charge")).isEqualTo("800.00");

        // And it works as the next month's prefill: marked amounts carry, the others are 0.
        JsonNode next = draft(employee, "2033-06");
        assertThat(amountOf(next, "INCOME", "Salary")).isEqualTo("25000.00");
        assertThat(amountOf(next, "INCOME", "Service Charge")).isEqualTo("0.00");
        assertThat(next.get("employeeName").asString()).isEqualTo("Mr.Eve Example");
    }

    @Test
    void saveAsProfile_unmarkedLinesLeaveTheProfile_butOtherLabelsAreLeftAlone_andBadMarksAreRefused() throws Exception {
        profile(employee, profileBody(Map.of(), Map.of("INCOME:Salary", "1000", "INCOME:Tip", "10", "INCOME:Legacy", "5")));
        JsonNode slip = saved(draft(employee, THIS_MONTH), Map.of("INCOME:Salary", "2000", "INCOME:Tip", "20"));

        MockHttpServletResponse response = saveAsProfile(hr, slip, "INCOME:Salary");
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        JsonNode lines = json(response).get("standardLines");
        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).get("label").asString()).isEqualTo("Salary");
        assertThat(lines.get(0).get("amount").asString()).isEqualTo("2000.00");
        assertThat(lines.get(1).get("label").asString()).as("not on the slip, so untouched").isEqualTo("Legacy");

        assertThat(saveAsProfile(hr, slip, "INCOME:Nope").getStatus()).isEqualTo(400);
        assertThat(saveAsProfile(hr, slip, "INCOME:Salary", "INCOME:Salary").getStatus()).isEqualTo(400);

        issued(slip);
        assertThat(send(post("/payslips/" + id(slip) + "/void").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"), hr).getStatus())
                .isEqualTo(200);
        assertThat(saveAsProfile(hr, slip, "INCOME:Salary").getStatus()).as("a void slip").isEqualTo(409);
    }

    // ---- the Employees tab ------------------------------------------------------------------------------

    @Test
    void overview_listsActiveEmployeesAndInactiveOnesWithAProfile_withTheTemplatesLines() throws Exception {
        UserEntity goneWith = user("Gwen Gone", Role.WAITER);
        UserEntity goneWithout = user("Gil Gone", Role.WAITER);
        profile(goneWith, profileBody(Map.of("position", "Cook"), Map.of()));
        goneWith.setActive(false);
        goneWithout.setActive(false);
        userRepository.saveAndFlush(goneWith);
        userRepository.saveAndFlush(goneWithout);

        JsonNode overview = json(send(get("/payslips/profiles"), hr));
        assertThat(overview.get("incomeLines").get(0).get("label").asString()).isEqualTo("Salary");
        assertThat(overview.get("deductionLines")).hasSize(7);
        assertThat(overviewEntry(employee).get("hasProfile").asBoolean()).isFalse();
        assertThat(overviewEntry(employee).get("employeeName").asString()).isEqualTo("Eve Employee");
        assertThat(overviewEntry(goneWith).get("active").asBoolean()).isFalse();
        assertThat(overviewEntry(goneWith).get("hasProfile").asBoolean()).isTrue();
        assertThat(overviewEntry(goneWithout)).isNull();
    }

    @Test
    void aRefusedSave_saysWhyOnTheFieldAndStoresNothing() throws Exception {
        for (String bad : List.of("abc", "-5", "1.234", "10000000", "1e3")) {
            MockHttpServletResponse response = putProfile(hr, employee, profileBody(Map.of("position", "Cook"), Map.of("INCOME:Salary", bad)));
            assertThat(response.getStatus()).as(bad).isEqualTo(400);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).as(bad).contains("standardLines").contains("Salary");
        }
        ObjectNode twice = profileBody(Map.of(), Map.of("INCOME:Salary", "1"));
        ObjectNode second = ((ArrayNode) twice.get("standardLines")).addObject();
        second.put("side", "INCOME");
        second.put("label", "Salary");
        second.put("amount", "2");
        assertThat(putProfile(hr, employee, twice).getStatus()).isEqualTo(400);
        assertThat(putProfile(hr, employee, profileBody(Map.of("position", "x".repeat(81)), Map.of())).getStatus()).isEqualTo(400);
        assertThat(putProfile(hr, employee, profileBody(Map.of("joinDate", "2026-13-40"), Map.of())).getStatus()).isEqualTo(400);
        assertThat(profileRepository.findByEmployeeUserId(employee.getId())).isEmpty();

        // A blank amount is simply no standard amount; text is trimmed and blank clears.
        JsonNode ok = profile(employee, profileBody(Map.of("position", "  Cook  ", "department", "   "), Map.of("INCOME:Salary", "", "INCOME:Tip", "0")));
        assertThat(ok.get("position").asString()).isEqualTo("Cook");
        assertThat(ok.hasNonNull("department")).isFalse();
        assertThat(ok.get("standardLines")).hasSize(1);
        assertThat(ok.get("standardLines").get(0).get("amount").asString()).isEqualTo("0.00");
        assertThat(putProfile(hr, user("Nobody Real", Role.WAITER), profileBody(Map.of(), Map.of())).getStatus()).isEqualTo(200);
        MockHttpServletResponse missing = send(put("/payslips/profiles/no-such-user").contentType(MediaType.APPLICATION_JSON)
                .content(profileBody(Map.of(), Map.of()).toString()), hr);
        assertThat(missing.getStatus()).isEqualTo(404);
    }

    // ---- who may ----------------------------------------------------------------------------------------

    @Test
    void aManagerWithoutHr_getsNothing_whileHrBelowManagerAndAdminDo() throws Exception {
        JsonNode slip = draft(employee, THIS_MONTH);
        String body = profileBody(Map.of("position", "Cook"), Map.of("INCOME:Salary", "100")).toString();
        UserEntity cashier = user("Cass Cashier", Role.CASHIER);
        for (UserEntity denied : List.of(manager, cashier)) {
            String who = denied.getRole().toString();
            assertThat(send(get("/payslips/profiles"), denied).getStatus()).as(who + " list").isEqualTo(403);
            assertThat(send(put("/payslips/profiles/" + employee.getId()).contentType(MediaType.APPLICATION_JSON).content(body), denied).getStatus())
                    .as(who + " put").isEqualTo(403);
            assertThat(saveAsProfile(denied, slip, "INCOME:Salary").getStatus()).as(who + " save-as-profile").isEqualTo(403);
        }
        assertThat(profileRepository.findByEmployeeUserId(employee.getId())).as("nothing changed").isEmpty();

        for (UserEntity allowed : List.of(hr, admin)) {
            assertThat(send(get("/payslips/profiles"), allowed).getStatus()).isEqualTo(200);
            assertThat(send(put("/payslips/profiles/" + employee.getId()).contentType(MediaType.APPLICATION_JSON).content(body), allowed).getStatus()).isEqualTo(200);
            assertThat(saveAsProfile(allowed, slip, "INCOME:Salary").getStatus()).isEqualTo(200);
        }
    }

    // ---- audit ------------------------------------------------------------------------------------------

    @Test
    void theAuditLog_namesTheEmployeeAndTheFields_neverAnAmountOrAText_andAnUnchangedSaveWritesNothing() throws Exception {
        ObjectNode body = profileBody(Map.of("displayName", "Mr.Secretname Example", "position", "Chief Hidden Position"),
                Map.of("INCOME:Salary", "1234567.89"));
        profile(employee, body);
        profile(employee, body); // unchanged
        profile(employee, profileBody(Map.of("displayName", "Mr.Secretname Example", "position", "Chief Hidden Position"),
                Map.of("INCOME:Salary", "7654321.09", "DEDUCTION:Staff Meal", "4321.09")));
        JsonNode slip = saved(draft(user("Una Unrelated", Role.WAITER), THIS_MONTH), Map.of("INCOME:Salary", "9876543.21"));
        assertThat(saveAsProfile(hr, slip, "INCOME:Salary").getStatus()).isEqualTo(200);

        List<String> texts = auditLogRepository.findAll().stream()
                .filter(a -> userIds.contains(a.getActorUserId()) && a.getAction().getValue().equals("PAYSLIP_PROFILE_UPDATED"))
                .map(a -> a.getSummary())
                .toList();
        assertThat(texts).hasSize(3);
        assertThat(texts).allSatisfy(t -> assertThat(t).doesNotContain("1234567", "1,234,567", "7654321", "4321", "9876543", "฿",
                "Secretname", "Hidden Position"));
        assertThat(texts).anySatisfy(t -> assertThat(t).contains("Eve Employee").contains("created").contains("name").contains("position").contains("fixed amounts"));
        assertThat(texts).anySatisfy(t -> assertThat(t).contains("Eve Employee").contains("changed: fixed amounts"));
    }
}
