package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.sunsetbeach.entity.PayslipEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.repository.PayslipLineRepository;
import com.sunsetbeach.repository.PayslipRepository;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.StaffPrincipal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
 * Payslips through the real filter chain: the tests that would catch a wrong number (a total, a prefill from the
 * wrong slip), a leak (an amount in the audit log, a manager reading salaries) or a broken record (two live slips
 * for one month, an issued slip edited). Shares the notification tests' context and its fixed clock (May 2033).
 */
class PayslipTests extends NotificationTestBase {

    private static final String THIS_MONTH = "2033-05";
    private static final String LAST_MONTH = "2033-04";
    private static final String TWO_BACK = "2033-03";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PayslipRepository payslipRepository;
    @Autowired private PayslipLineRepository payslipLineRepository;
    @Autowired private PayslipSettingsService payslipSettingsService;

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
    void removePayslips() throws Exception {
        for (PayslipEntity p : payslipRepository.findAll()) {
            if (userIds.contains(p.getEmployeeUserId())) {
                payslipLineRepository.deleteAll(payslipLineRepository.findByPayslipId(p.getId()));
                payslipRepository.deleteById(p.getId());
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

    private <T extends AbstractMockHttpServletRequestBuilder<?>> T as(T request, UserEntity who) {
        request.header("Authorization", "Bearer " + jwtService.issue(new StaffPrincipal(who.getId(), who.getEmail(), who.getRole())));
        return request;
    }

    private MockHttpServletResponse send(AbstractMockHttpServletRequestBuilder<?> request, UserEntity who) throws Exception {
        return mockMvc.perform(as(request, who)).andReturn().getResponse();
    }

    private JsonNode json(MockHttpServletResponse response) throws Exception {
        return objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    }

    private MockHttpServletResponse create(UserEntity who, UserEntity forEmployee, String period) throws Exception {
        return send(post("/payslips").contentType(MediaType.APPLICATION_JSON)
                .content("{\"employeeUserId\":\"" + forEmployee.getId() + "\",\"period\":\"" + period + "\"}"), who);
    }

    private JsonNode draft(UserEntity forEmployee, String period) throws Exception {
        MockHttpServletResponse response = create(hr, forEmployee, period);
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
            if (line.hasNonNull("note")) {
                l.put("note", line.get("note").asString());
            }
        }
        return body;
    }

    private MockHttpServletResponse save(JsonNode slip, ObjectNode body, UserEntity who) throws Exception {
        return send(patch("/payslips/" + slip.get("id").asString()).contentType(MediaType.APPLICATION_JSON).content(body.toString()), who);
    }

    private JsonNode saved(JsonNode slip, Map<String, String> amounts) throws Exception {
        MockHttpServletResponse response = save(slip, body(slip, amounts), hr);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json(response);
    }

    private JsonNode issued(JsonNode slip) throws Exception {
        MockHttpServletResponse response = send(post("/payslips/" + slip.get("id").asString() + "/issue"), hr);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json(response);
    }

    private static String amountOf(JsonNode slip, String side, String label) {
        for (JsonNode line : slip.get("lines")) {
            if (line.get("side").asString().equals(side) && line.get("label").asString().equals(label)) {
                return line.get("amount").asString();
            }
        }
        throw new AssertionError("no line " + side + ":" + label);
    }

    private static String id(JsonNode node) {
        return node.get("id").asString();
    }

    // ---- totals -----------------------------------------------------------------------------------------

    @Test
    void totals_areComputedByTheServerFromTheLines_zeroAndEmptyLinesCountAsZero() throws Exception {
        JsonNode slip = draft(employee, THIS_MONTH);
        assertThat(slip.get("netIncome").asString()).isEqualTo("0.00");
        assertThat(slip.get("lines")).hasSize(14);

        JsonNode saved = saved(slip, Map.of(
                "INCOME:Salary", "30000",
                "INCOME:Service Charge", "1234.5",
                "INCOME:Tip", "",
                "INCOME:Other", "0",
                "DEDUCTION:Social Security", "750.00",
                "DEDUCTION:Staff Meal", "-",
                "DEDUCTION:Provident Fund", "300.25"));

        assertThat(saved.get("totalIncome").asString()).isEqualTo("31234.50");
        assertThat(saved.get("totalDeduction").asString()).isEqualTo("1050.25");
        assertThat(saved.get("netIncome").asString()).isEqualTo("30184.25");
        assertThat(amountOf(saved, "INCOME", "Tip")).isEqualTo("0.00");
        assertThat(amountOf(saved, "DEDUCTION", "Staff Meal")).isEqualTo("0.00");

        // Read again: the same figures, from the database, in the template's order, income before deduction.
        JsonNode reread = json(send(get("/payslips/" + id(slip)), hr));
        assertThat(reread.get("netIncome").asString()).isEqualTo("30184.25");
        assertThat(reread.get("lines").get(0).get("label").asString()).isEqualTo("Salary");
        assertThat(reread.get("lines").get(7).get("side").asString()).isEqualTo("DEDUCTION");
        JsonNode listed = json(send(get("/payslips?period=" + THIS_MONTH), hr)).get(0);
        assertThat(listed.get("netIncome").asString()).isEqualTo("30184.25");
    }

    @Test
    void aSaveThatWouldMakeTheNetNegative_isRefusedAndChangesNothing() throws Exception {
        JsonNode slip = saved(draft(employee, THIS_MONTH), Map.of("INCOME:Salary", "1000"));

        MockHttpServletResponse response = save(slip, body(slip, Map.of("DEDUCTION:Electricity", "1000.01")), hr);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(json(response).get("error").get("fieldErrors").has("lines")).isTrue();
        JsonNode reread = json(send(get("/payslips/" + id(slip)), hr));
        assertThat(amountOf(reread, "DEDUCTION", "Electricity")).isEqualTo("0.00");
        assertThat(reread.get("netIncome").asString()).isEqualTo("1000.00");
    }

    @Test
    void badAmounts_areRefusedOnLines_inWords() throws Exception {
        JsonNode slip = draft(employee, THIS_MONTH);
        for (String bad : List.of("abc", "-5", "10.001", "10000000", "1e3x")) {
            MockHttpServletResponse response = save(slip, body(slip, Map.of("INCOME:Salary", bad)), hr);
            assertThat(response.getStatus()).as(bad).isEqualTo(400);
            assertThat(json(response).get("error").get("fieldErrors").get("lines").get(0).asString()).contains("Salary");
        }
        // The edge that is allowed.
        assertThat(saved(slip, Map.of("INCOME:Salary", "9999999.99")).get("netIncome").asString()).isEqualTo("9999999.99");
    }

    @Test
    void theLineListMustBeTheSlipsOwn_andANoteOnlyWhereTheTemplateAllowsOne() throws Exception {
        JsonNode slip = draft(employee, THIS_MONTH);

        ObjectNode missing = body(slip, Map.of());
        ((ArrayNode) missing.get("lines")).remove(0);
        assertThat(save(slip, missing, hr).getStatus()).isEqualTo(400);

        ObjectNode foreign = body(slip, Map.of());
        ((ObjectNode) foreign.get("lines").get(0)).put("id", "someone-elses-line");
        assertThat(save(slip, foreign, hr).getStatus()).isEqualTo(400);

        ObjectNode noteOnSalary = body(slip, Map.of());
        ((ObjectNode) noteOnSalary.get("lines").get(0)).put("note", "bonus");
        assertThat(save(slip, noteOnSalary, hr).getStatus()).isEqualTo(400);

        ObjectNode noteOnOther = body(slip, Map.of("INCOME:Other", "100"));
        for (JsonNode line : noteOnOther.get("lines")) {
            if (id(line).equals(id(findLine(slip, "INCOME", "Other")))) {
                ((ObjectNode) line).put("note", "uniform");
            }
        }
        JsonNode ok = json(save(slip, noteOnOther, hr));
        assertThat(findLine(ok, "INCOME", "Other").get("displayLabel").asString()).isEqualTo("Other (uniform)");
        assertThat(findLine(ok, "INCOME", "Other").get("label").asString()).isEqualTo("Other");
    }

    private static JsonNode findLine(JsonNode slip, String side, String label) {
        for (JsonNode line : slip.get("lines")) {
            if (line.get("side").asString().equals(side) && line.get("label").asString().equals(label)) {
                return line;
            }
        }
        throw new AssertionError("no line " + side + ":" + label);
    }

    // ---- prefill / prepare ------------------------------------------------------------------------------

    @Test
    void aNewSlip_isPrefilledFromTheLatestNonVoidSlip_neverFromAVoidOne() throws Exception {
        JsonNode march = saved(draft(employee, TWO_BACK), Map.of("INCOME:Salary", "20000", "DEDUCTION:Electricity", "150"));
        // The snapshot fields of March are what a later slip starts with.
        ObjectNode marchBody = body(march, Map.of());
        marchBody.put("position", "Waiter");
        marchBody.put("department", "F&B Dept.");
        marchBody.put("codeName", "Eve");
        marchBody.put("joinDate", "2026-05-01");
        assertThat(save(march, marchBody, hr).getStatus()).isEqualTo(200);
        issued(march);

        JsonNode april = saved(draft(employee, LAST_MONTH), Map.of("INCOME:Salary", "99999"));
        issued(april);
        assertThat(send(post("/payslips/" + id(april) + "/void").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"wrong month\"}"), hr).getStatus()).isEqualTo(200);

        JsonNode may = draft(employee, THIS_MONTH);

        assertThat(amountOf(may, "INCOME", "Salary")).isEqualTo("20000.00");
        assertThat(amountOf(may, "DEDUCTION", "Electricity")).isEqualTo("150.00");
        assertThat(may.get("position").asString()).isEqualTo("Waiter");
        assertThat(may.get("department").asString()).isEqualTo("F&B Dept.");
        assertThat(may.get("codeName").asString()).isEqualTo("Eve");
        assertThat(may.get("joinDate").asString()).isEqualTo("2026-05-01");
    }

    @Test
    void aFirstSlip_startsFromTheUserRecord_withZeroAmounts() throws Exception {
        JsonNode slip = draft(employee, THIS_MONTH);
        assertThat(slip.get("employeeName").asString()).isEqualTo("Eve Employee");
        assertThat(slip.get("netIncome").asString()).isEqualTo("0.00");
        assertThat(slip.get("status").asString()).isEqualTo("DRAFT");
        assertThat(slip.get("companyNameTh").asString()).isNotBlank();
        assertThat(slip.get("title").asString()).contains("Pay Slip");
    }

    @Test
    void prepare_createsDraftsForLastMonthsPeople_onceAndNeverOverwrites() throws Exception {
        UserEntity second = user("Sam Second", Role.WAITER);
        UserEntity gone = user("Gus Gone", Role.WAITER);
        UserEntity nobody = user("Nina Nobody", Role.WAITER);
        saved(draft(employee, LAST_MONTH), Map.of("INCOME:Salary", "21000"));
        saved(draft(second, LAST_MONTH), Map.of("INCOME:Salary", "22000"));
        saved(draft(gone, LAST_MONTH), Map.of("INCOME:Salary", "23000"));
        gone.setActive(false);
        userRepository.saveAndFlush(gone);

        MockHttpServletResponse first = send(post("/payslips/prepare").contentType(MediaType.APPLICATION_JSON)
                .content("{\"period\":\"" + THIS_MONTH + "\"}"), hr);
        assertThat(first.getStatus()).isEqualTo(200);
        JsonNode created = json(first).get("created");
        assertThat(created).hasSize(2);
        assertThat(created.get(0).get("netIncome").asString()).isEqualTo("21000.00"); // Eve before Sam
        assertThat(created.get(1).get("netIncome").asString()).isEqualTo("22000.00");

        // Someone edits one of them; a second prepare must neither add nor overwrite.
        JsonNode eves = json(send(get("/payslips/" + id(created.get(0))), hr));
        saved(eves, Map.of("INCOME:Salary", "21500"));
        JsonNode again = json(send(post("/payslips/prepare").contentType(MediaType.APPLICATION_JSON)
                .content("{\"period\":\"" + THIS_MONTH + "\"}"), hr));
        assertThat(again.get("created")).isEmpty();
        assertThat(json(send(get("/payslips/" + id(created.get(0))), hr)).get("netIncome").asString()).isEqualTo("21500.00");
        assertThat(json(send(get("/payslips?period=" + THIS_MONTH + "&employeeUserId=" + nobody.getId()), hr))).isEmpty();
        assertThat(json(send(get("/payslips?period=" + THIS_MONTH + "&employeeUserId=" + gone.getId()), hr))).isEmpty();
    }

    @Test
    void periodLimits_andADeactivatedEmployee() throws Exception {
        assertThat(create(hr, employee, "2033-06").getStatus()).as("next month is open").isEqualTo(201);
        assertThat(create(hr, employee, "2033-07").getStatus()).as("two months ahead").isEqualTo(400);
        assertThat(create(hr, employee, "2020-01").getStatus()).as("the past is open").isEqualTo(201);
        assertThat(create(hr, employee, "2033-13").getStatus()).isEqualTo(400);
        assertThat(send(post("/payslips/prepare").contentType(MediaType.APPLICATION_JSON).content("{\"period\":\"2033-07\"}"), hr).getStatus())
                .isEqualTo(400);

        UserEntity left = user("Lee Left", Role.WAITER);
        left.setActive(false);
        userRepository.saveAndFlush(left);
        assertThat(create(hr, left, THIS_MONTH).getStatus()).isEqualTo(400);
        assertThat(create(hr, employee, THIS_MONTH).getStatus()).isEqualTo(201);
        assertThat(send(post("/payslips").contentType(MediaType.APPLICATION_JSON)
                .content("{\"employeeUserId\":\"nobody\",\"period\":\"" + THIS_MONTH + "\"}"), hr).getStatus()).isEqualTo(404);
    }

    // ---- states -----------------------------------------------------------------------------------------

    @Test
    void anIssuedSlip_cannotBeEditedDeletedOrIssuedAgain_andADraftCannotBeVoided() throws Exception {
        JsonNode slip = saved(draft(employee, THIS_MONTH), Map.of("INCOME:Salary", "5000"));
        assertThat(send(post("/payslips/" + id(slip) + "/void").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"), hr).getStatus())
                .as("a draft is deleted, not voided").isEqualTo(409);
        JsonNode issued = issued(slip);
        assertThat(issued.get("status").asString()).isEqualTo("ISSUED");

        assertThat(save(slip, body(slip, Map.of("INCOME:Salary", "6000")), hr).getStatus()).isEqualTo(409);
        assertThat(send(delete("/payslips/" + id(slip)), hr).getStatus()).isEqualTo(409);
        assertThat(send(post("/payslips/" + id(slip) + "/issue"), hr).getStatus()).isEqualTo(409);
        assertThat(json(send(get("/payslips/" + id(slip)), hr)).get("netIncome").asString()).isEqualTo("5000.00");
    }

    @Test
    void aDraftCanBeDeleted_andThenTheMonthIsFreeAgain() throws Exception {
        JsonNode slip = draft(employee, THIS_MONTH);
        assertThat(send(delete("/payslips/" + id(slip)), hr).getStatus()).isEqualTo(200);
        assertThat(send(get("/payslips/" + id(slip)), hr).getStatus()).isEqualTo(404);
        assertThat(create(hr, employee, THIS_MONTH).getStatus()).isEqualTo(201);
    }

    @Test
    void voidAndCorrect_leaveExactlyOneLiveSlipForTheMonth() throws Exception {
        JsonNode slip = issued(saved(draft(employee, THIS_MONTH), Map.of("INCOME:Salary", "7000", "DEDUCTION:Provident Fund", "70")));

        MockHttpServletResponse second = create(hr, employee, THIS_MONTH);
        assertThat(second.getStatus()).isEqualTo(409);
        assertThat(json(second).get("error").asString()).contains("Eve Employee").contains("May 2033");

        assertThat(send(post("/payslips/" + id(slip) + "/correct").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"  \"}"), hr).getStatus())
                .as("a reason is required").isEqualTo(400);
        assertThat(json(send(get("/payslips/" + id(slip)), hr)).get("status").asString()).isEqualTo("ISSUED");

        MockHttpServletResponse corrected = send(post("/payslips/" + id(slip) + "/correct").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"salary typed wrong\"}"), hr);
        assertThat(corrected.getStatus()).as(corrected.getContentAsString()).isEqualTo(200);
        JsonNode replacement = json(corrected);
        assertThat(replacement.get("status").asString()).isEqualTo("DRAFT");
        assertThat(id(replacement)).isNotEqualTo(id(slip));
        assertThat(amountOf(replacement, "INCOME", "Salary")).isEqualTo("7000.00");
        assertThat(amountOf(replacement, "DEDUCTION", "Provident Fund")).isEqualTo("70.00");

        JsonNode old = json(send(get("/payslips/" + id(slip)), hr));
        assertThat(old.get("status").asString()).isEqualTo("VOID");
        assertThat(old.get("voidReason").asString()).isEqualTo("salary typed wrong");
        assertThat(old.get("netIncome").asString()).as("a void slip keeps its figures").isEqualTo("6930.00");

        JsonNode month = json(send(get("/payslips?period=" + THIS_MONTH), hr));
        assertThat(month).hasSize(2);
        assertThat(payslipRepository.findByEmployeeUserIdAndPeriod(employee.getId(), THIS_MONTH).stream()
                .filter(p -> !p.getStatus().equals("VOID"))).hasSize(1);

        // Plain void works the same and frees the month for a fresh draft.
        issued(replacement);
        assertThat(send(post("/payslips/" + id(replacement) + "/void").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"again\"}"), hr).getStatus())
                .isEqualTo(200);
        assertThat(send(post("/payslips/" + id(replacement) + "/void").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"again\"}"), hr).getStatus())
                .as("already void").isEqualTo(409);
        assertThat(create(hr, employee, THIS_MONTH).getStatus()).isEqualTo(201);
    }

    @Test
    void twoCreatesRacingForTheSameEmployeeAndMonth_theIndexLetsExactlyOneThrough() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier barrier = new CyclicBarrier(2);
            List<Callable<Integer>> calls = new ArrayList<>();
            for (UserEntity caller : List.of(hr, admin)) {
                calls.add(() -> {
                    barrier.await();
                    return create(caller, employee, THIS_MONTH).getStatus();
                });
            }
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : pool.invokeAll(calls)) {
                statuses.add(f.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(payslipRepository.findByEmployeeUserIdAndPeriod(employee.getId(), THIS_MONTH)).hasSize(1);
    }

    // ---- the template -----------------------------------------------------------------------------------

    @Test
    void aTemplateChange_neverChangesASlipAlreadyMade_butTheNextOneUsesIt() throws Exception {
        originalTemplate = json(send(get("/settings/payslip"), admin));
        assertThat(originalTemplate.get("incomeLines").get(0).get("label").asString()).isEqualTo("Salary");
        assertThat(originalTemplate.get("deductionLines")).hasSize(7);
        assertThat(originalTemplate.get("companyNameTh").asString()).startsWith("บริษัท");

        JsonNode before = saved(draft(employee, LAST_MONTH), Map.of("INCOME:Salary", "10000"));
        JsonNode issuedBefore = issued(before);
        JsonNode untouchedDraft = draft(user("Dan Draft", Role.WAITER), LAST_MONTH);

        ObjectNode changed = (ObjectNode) originalTemplate.deepCopy();
        changed.remove("updatedAt");
        changed.put("title", "Salary statement");
        ((ObjectNode) changed.get("incomeLines").get(0)).put("label", "Basic pay");
        ((ArrayNode) changed.get("deductionLines")).remove(6);
        MockHttpServletResponse put = send(put("/settings/payslip").contentType(MediaType.APPLICATION_JSON).content(changed.toString()), admin);
        assertThat(put.getStatus()).as(put.getContentAsString()).isEqualTo(200);

        JsonNode afterIssued = json(send(get("/payslips/" + id(before)), hr));
        assertThat(afterIssued.get("title").asString()).isEqualTo(issuedBefore.get("title").asString());
        assertThat(afterIssued.get("lines")).hasSize(14);
        assertThat(amountOf(afterIssued, "INCOME", "Salary")).isEqualTo("10000.00");
        JsonNode draftLabels = json(send(get("/payslips/" + id(untouchedDraft)), hr));
        assertThat(draftLabels.get("lines")).as("labels are frozen on a draft too").hasSize(14);
        assertThat(findLine(draftLabels, "INCOME", "Salary").get("label").asString()).isEqualTo("Salary");

        JsonNode next = draft(employee, THIS_MONTH);
        assertThat(next.get("lines")).hasSize(13);
        assertThat(next.get("title").asString()).isEqualTo("Salary statement");
        assertThat(next.get("lines").get(0).get("label").asString()).isEqualTo("Basic pay");
        assertThat(amountOf(next, "INCOME", "Basic pay")).as("a renamed label has nothing to match").isEqualTo("0.00");

        // A draft picks up the company texts when it is issued; an issued slip never changes again.
        assertThat(issued(untouchedDraft).get("title").asString()).isEqualTo("Salary statement");
    }

    @Test
    void anUnchangedTemplatePut_writesNothing_andABadOneIsRefused() throws Exception {
        originalTemplate = json(send(get("/settings/payslip"), admin));
        ObjectNode same = (ObjectNode) originalTemplate.deepCopy();
        same.remove("updatedAt");
        assertThat(send(put("/settings/payslip").contentType(MediaType.APPLICATION_JSON).content(same.toString()), admin).getStatus()).isEqualTo(200);
        assertThat(auditLogRepository.findAll().stream()
                .filter(a -> userIds.contains(a.getActorUserId()) && a.getAction().getValue().equals("PAYSLIP_SETTINGS_UPDATED"))).isEmpty();

        ObjectNode empty = (ObjectNode) same.deepCopy();
        ((ArrayNode) empty.get("incomeLines")).removeAll();
        assertThat(send(put("/settings/payslip").contentType(MediaType.APPLICATION_JSON).content(empty.toString()), admin).getStatus()).isEqualTo(400);
        ObjectNode longLabel = (ObjectNode) same.deepCopy();
        ((ObjectNode) longLabel.get("incomeLines").get(0)).put("label", "x".repeat(61));
        assertThat(send(put("/settings/payslip").contentType(MediaType.APPLICATION_JSON).content(longLabel.toString()), admin).getStatus()).isEqualTo(400);
        assertThat(json(send(get("/settings/payslip"), admin)).get("incomeLines").get(0).get("label").asString()).isEqualTo("Salary");
    }

    // ---- who may -----------------------------------------------------------------------------------------

    @Test
    void aManagerWithoutHr_getsNothing_whileHrBelowManagerAndAdminDo() throws Exception {
        JsonNode slip = draft(employee, THIS_MONTH);
        String id = id(slip);
        String body = body(slip, Map.of()).toString();
        String voidBody = "{\"reason\":\"x\"}";

        UserEntity cashier = user("Cass Cashier", Role.CASHIER);
        UserEntity waiter = user("Will Waiter", Role.WAITER);
        for (UserEntity denied : List.of(manager, cashier, waiter)) {
            String who = denied.getRole().toString();
            assertThat(send(get("/payslips?period=" + THIS_MONTH), denied).getStatus()).as(who + " list").isEqualTo(403);
            assertThat(send(get("/payslips/" + id), denied).getStatus()).as(who + " get").isEqualTo(403);
            assertThat(create(denied, user("Tmp " + who, Role.WAITER), THIS_MONTH).getStatus()).as(who + " create").isEqualTo(403);
            assertThat(send(post("/payslips/prepare").contentType(MediaType.APPLICATION_JSON).content("{\"period\":\"" + THIS_MONTH + "\"}"), denied).getStatus())
                    .as(who + " prepare").isEqualTo(403);
            assertThat(send(patch("/payslips/" + id).contentType(MediaType.APPLICATION_JSON).content(body), denied).getStatus()).as(who + " patch").isEqualTo(403);
            assertThat(send(post("/payslips/" + id + "/issue"), denied).getStatus()).as(who + " issue").isEqualTo(403);
            assertThat(send(post("/payslips/" + id + "/void").contentType(MediaType.APPLICATION_JSON).content(voidBody), denied).getStatus()).as(who + " void").isEqualTo(403);
            assertThat(send(post("/payslips/" + id + "/correct").contentType(MediaType.APPLICATION_JSON).content(voidBody), denied).getStatus()).as(who + " correct").isEqualTo(403);
            assertThat(send(delete("/payslips/" + id), denied).getStatus()).as(who + " delete").isEqualTo(403);
            assertThat(send(get("/settings/payslip"), denied).getStatus()).as(who + " settings").isEqualTo(403);
        }
        assertThat(payslipRepository.findById(id)).as("nothing changed").isPresent();

        for (UserEntity allowed : List.of(hr, admin)) {
            assertThat(send(get("/payslips?period=" + THIS_MONTH), allowed).getStatus()).isEqualTo(200);
            assertThat(send(get("/payslips/" + id), allowed).getStatus()).isEqualTo(200);
            assertThat(send(patch("/payslips/" + id).contentType(MediaType.APPLICATION_JSON).content(body), allowed).getStatus()).isEqualTo(200);
        }
        // The template is the administrators' alone, the HR director included.
        assertThat(send(get("/settings/payslip"), hr).getStatus()).isEqualTo(403);
        assertThat(send(get("/settings/payslip"), admin).getStatus()).isEqualTo(200);
    }

    @Test
    void history_listsOneEmployeesSlipsNewestMonthFirst_andNeedsAFilter() throws Exception {
        draft(employee, TWO_BACK);
        draft(employee, THIS_MONTH);
        draft(employee, LAST_MONTH);
        JsonNode history = json(send(get("/payslips?employeeUserId=" + employee.getId()), hr));
        assertThat(history).hasSize(3);
        assertThat(history.get(0).get("period").asString()).isEqualTo(THIS_MONTH);
        assertThat(history.get(2).get("period").asString()).isEqualTo(TWO_BACK);
        assertThat(send(get("/payslips"), hr).getStatus()).isEqualTo(400);
    }

    // ---- audit -------------------------------------------------------------------------------------------

    @Test
    void theAuditLog_namesTheEmployeeAndMonth_butNeverAnAmount() throws Exception {
        JsonNode slip = draft(employee, THIS_MONTH);
        JsonNode saved = saved(slip, Map.of("INCOME:Salary", "1234567.89", "DEDUCTION:Electricity", "4321.09"));
        issued(saved);
        assertThat(send(post("/payslips/" + id(slip) + "/correct").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"typo\"}"), admin).getStatus())
                .isEqualTo(200);

        List<String> texts = auditLogRepository.findAll().stream()
                .filter(a -> userIds.contains(a.getActorUserId()) && a.getAction().getValue().startsWith("PAYSLIP"))
                .map(a -> a.getSummary())
                .toList();
        assertThat(texts).hasSizeGreaterThanOrEqualTo(5);
        assertThat(texts).allSatisfy(t -> assertThat(t).doesNotContain("1234567", "1,234,567", "4321", "4,321", "฿").contains("Eve Employee"));
        assertThat(texts).anySatisfy(t -> assertThat(t).contains("May 2033").contains("issued"));
        assertThat(texts).anySatisfy(t -> assertThat(t).contains("voided: typo"));
    }
}
