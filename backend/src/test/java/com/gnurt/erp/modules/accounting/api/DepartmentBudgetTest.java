package com.gnurt.erp.modules.accounting.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #107 - departmental budgets & actual-vs-budget utilization.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DepartmentBudgetTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void budgetVsActualTracksOkWarningExceededAndUpdate() throws Exception {
        String adminAuth = adminAuth();
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");

        LocalDate today = LocalDate.now();
        String fiscalPeriodId = ensureFiscalPeriod(adminAuth, today);
        UUID departmentId = createDepartment(adminAuth);
        UUID expenseAccountId = createExpenseAccount(adminAuth);
        UUID creditAccountId = jdbcTemplate.queryForObject(
                "select id from accounts where code = '2010'", UUID.class);

        MvcResult created = mockMvc.perform(post("/api/v1/accounting/budgets")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fiscalPeriodId", fiscalPeriodId,
                                "departmentId", departmentId,
                                "accountId", expenseAccountId,
                                "budgetAmount", 1000,
                                "warningThresholdPct", 90,
                                "notes", "Monthly department budget"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.budgetAmount").value(1000.0))
                .andExpect(jsonPath("$.data.warningThresholdPct").value(90.0))
                .andExpect(jsonPath("$.data.departmentCode").isNotEmpty())
                .andExpect(jsonPath("$.data.accountCode").value(org.hamcrest.Matchers.startsWith("TEXP")))
                .andReturn();
        JsonNode budget = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        String budgetId = budget.path("id").asText();

        // duplicate (period, department, account) -> 409
        mockMvc.perform(post("/api/v1/accounting/budgets")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fiscalPeriodId", fiscalPeriodId,
                                "departmentId", departmentId,
                                "accountId", expenseAccountId,
                                "budgetAmount", 500))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        // 400 actual -> 40% utilization -> OK
        postManualJournal(accountantAuth, today, expenseAccountId, creditAccountId, "400");
        JsonNode row = findBudgetRow(accountantAuth, fiscalPeriodId, departmentId, expenseAccountId);
        assertThat(row.path("actualAmount").decimalValue()).isEqualByComparingTo("400");
        assertThat(row.path("remainingAmount").decimalValue()).isEqualByComparingTo("600");
        assertThat(row.path("utilizationPct").decimalValue()).isEqualByComparingTo("40");
        assertThat(row.path("status").asText()).isEqualTo("OK");

        // +500 => 900 actual -> 90% -> WARNING
        postManualJournal(accountantAuth, today, expenseAccountId, creditAccountId, "500");
        row = findBudgetRow(accountantAuth, fiscalPeriodId, departmentId, expenseAccountId);
        assertThat(row.path("actualAmount").decimalValue()).isEqualByComparingTo("900");
        assertThat(row.path("utilizationPct").decimalValue()).isEqualByComparingTo("90");
        assertThat(row.path("status").asText()).isEqualTo("WARNING");

        // +200 => 1100 actual -> 110% -> EXCEEDED
        postManualJournal(accountantAuth, today, expenseAccountId, creditAccountId, "200");
        row = findBudgetRow(accountantAuth, fiscalPeriodId, departmentId, expenseAccountId);
        assertThat(row.path("actualAmount").decimalValue()).isEqualByComparingTo("1100");
        assertThat(row.path("remainingAmount").decimalValue()).isEqualByComparingTo("-100");
        assertThat(row.path("utilizationPct").decimalValue()).isEqualByComparingTo("110");
        assertThat(row.path("status").asText()).isEqualTo("EXCEEDED");

        // update budget to 2000 -> 55% -> OK
        mockMvc.perform(put("/api/v1/accounting/budgets/" + budgetId)
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fiscalPeriodId", fiscalPeriodId,
                                "departmentId", departmentId,
                                "accountId", expenseAccountId,
                                "budgetAmount", 2000,
                                "warningThresholdPct", 90,
                                "notes", "Raised budget"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.budgetAmount").value(2000.0));
        row = findBudgetRow(accountantAuth, fiscalPeriodId, departmentId, expenseAccountId);
        assertThat(row.path("utilizationPct").decimalValue()).isEqualByComparingTo("55");
        assertThat(row.path("status").asText()).isEqualTo("OK");

        // list endpoint
        mockMvc.perform(get("/api/v1/accounting/budgets")
                        .param("fiscalPeriodId", fiscalPeriodId)
                        .param("departmentId", departmentId.toString())
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        // RBAC
        mockMvc.perform(post("/api/v1/accounting/budgets")
                        .header("Authorization", directorAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fiscalPeriodId", fiscalPeriodId,
                                "departmentId", departmentId,
                                "accountId", expenseAccountId,
                                "budgetAmount", 100))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/accounting/budgets"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode findBudgetRow(String auth, String fiscalPeriodId, UUID departmentId,
                                   UUID accountId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/accounting/budgets/vs-actual")
                        .param("fiscalPeriodId", fiscalPeriodId)
                        .param("departmentId", departmentId.toString())
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode row : objectMapper.readTree(result.getResponse().getContentAsString()).path("data")) {
            if (accountId.toString().equals(row.path("accountId").asText())) {
                return row;
            }
        }
        throw new IllegalStateException("budget row not found");
    }

    private void postManualJournal(String accountantAuth, LocalDate postingDate, UUID debitAccountId,
                                   UUID creditAccountId, String amount) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/accounting/journal-entries")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "postingDate", postingDate.toString(),
                                "description", "Budget test expense " + amount,
                                "sourceType", "MANUAL",
                                "lines", List.of(
                                        Map.of("accountId", debitAccountId, "debit", amount, "credit", 0),
                                        Map.of("accountId", creditAccountId, "debit", 0, "credit", amount))))))
                .andExpect(status().isCreated()).andReturn();
        String journalId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/accounting/journal-entries/" + journalId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());
    }

    private String ensureFiscalPeriod(String auth, LocalDate today) throws Exception {
        MvcResult list = mockMvc.perform(get("/api/v1/accounting/fiscal-periods").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        for (JsonNode period : objectMapper.readTree(list.getResponse().getContentAsString()).path("data")) {
            LocalDate start = LocalDate.parse(period.path("startDate").asText());
            LocalDate end = LocalDate.parse(period.path("endDate").asText());
            if (!today.isBefore(start) && !today.isAfter(end)) {
                return period.path("id").asText();
            }
        }
        MvcResult created = mockMvc.perform(post("/api/v1/accounting/fiscal-periods")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "BP" + suffix(),
                                "startDate", today.minusDays(3).toString(),
                                "endDate", today.plusDays(20).toString()))))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText();
    }

    private UUID createDepartment(String auth) throws Exception {
        MvcResult branches = mockMvc.perform(get("/api/v1/masterdata/branches").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        String branchId = objectMapper.readTree(branches.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/departments")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "code", "DB" + suffix(),
                                "name", "Budget Test Department"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createExpenseAccount(String auth) throws Exception {
        String code = "TEXP" + suffix();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/accounts")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "Budget Test Expense Account",
                                "accountType", "EXPENSE",
                                "normalBalance", "DEBIT",
                                "isPostable", true,
                                "isActive", true))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
