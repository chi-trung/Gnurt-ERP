package com.gnurt.erp.modules.hrm.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HrmPayrollTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void payrollRunDeductsUnpaidLeavePostsAccrualAndPayoutEntries() throws Exception {
        String hrAuth = bearer("hr@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        YearMonth period = YearMonth.now().plusMonths(4);
        String periodMonth = period.toString();
        String employeeCode = "NV-" + suffix();
        UUID employeeId = createEmployee(hrAuth, employeeCode, "20000000");

        // 2 unpaid leave days inside the payroll period, approved
        LocalDate leaveStart = period.atDay(10);
        MvcResult leave = mockMvc.perform(post("/api/v1/hrm/leave-requests")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeId", employeeId,
                                "leaveType", "UNPAID",
                                "startDate", leaveStart.toString(),
                                "endDate", leaveStart.plusDays(1).toString(),
                                "reason", "Unpaid personal leave"))))
                .andExpect(status().isCreated()).andReturn();
        String leaveId = objectMapper.readTree(leave.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/hrm/leave-requests/" + leaveId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk());

        // generate payroll run
        MvcResult generated = mockMvc.perform(post("/api/v1/hrm/payroll-runs")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("periodMonth", periodMonth))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.payrollNo").value(org.hamcrest.Matchers.startsWith("PAYR-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.periodMonth").value(periodMonth))
                .andReturn();
        JsonNode run = objectMapper.readTree(generated.getResponse().getContentAsString()).path("data");
        UUID runId = UUID.fromString(run.path("id").asText());

        JsonNode line = null;
        for (JsonNode candidate : run.path("lines")) {
            if (employeeCode.equals(candidate.path("employeeCode").asText())) {
                line = candidate;
            }
        }
        assertThat(line).isNotNull();
        assertThat(line.path("unpaidLeaveDays").decimalValue()).isEqualByComparingTo("2");
        BigDecimal workingDays = line.path("workingDays").decimalValue();
        BigDecimal dailyRate = new BigDecimal("20000000").divide(workingDays, 4, RoundingMode.HALF_UP);
        BigDecimal expectedGross = new BigDecimal("20000000")
                .subtract(dailyRate.multiply(new BigDecimal("2")).setScale(4, RoundingMode.HALF_UP));
        assertThat(line.path("grossSalary").decimalValue()).isEqualByComparingTo(expectedGross);
        assertThat(line.path("netSalary").decimalValue()).isLessThan(expectedGross);
        assertThat(line.path("deductionAmount").decimalValue()).isGreaterThan(BigDecimal.ZERO);

        BigDecimal totalGross = run.path("totalGross").decimalValue();
        BigDecimal totalNet = run.path("totalNet").decimalValue();
        BigDecimal totalDeduction = run.path("totalDeduction").decimalValue();

        // duplicate period is rejected
        mockMvc.perform(post("/api/v1/hrm/payroll-runs")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("periodMonth", periodMonth))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        // posting before approval is rejected
        mockMvc.perform(post("/api/v1/hrm/payroll-runs/" + runId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        mockMvc.perform(post("/api/v1/hrm/payroll-runs/" + runId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        MvcResult posted = mockMvc.perform(post("/api/v1/hrm/payroll-runs/" + runId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"))
                .andExpect(jsonPath("$.data.journalEntryId").isNotEmpty())
                .andReturn();
        String accrualJournalId = objectMapper.readTree(posted.getResponse().getContentAsString())
                .path("data").path("journalEntryId").asText();

        JsonNode accrual = getJournal(accountantAuth, accrualJournalId);
        assertThat(accrual.path("sourceType").asText()).isEqualTo("PAYROLL");
        assertThat(accrual.path("totalDebit").decimalValue())
                .isEqualByComparingTo(accrual.path("totalCredit").decimalValue());
        assertThat(accrualHas(accrual, "2210", "credit", totalNet)).isTrue();
        assertThat(accrual.path("lines").toString()).contains("2220");
        // employer insurance adds to the expense and to the insurance payable
        BigDecimal debit5110 = amountOn(accrual, "5110", "debit");
        assertThat(debit5110).isGreaterThan(totalGross);
        BigDecimal credit2220 = amountOn(accrual, "2220", "credit");
        assertThat(credit2220).isGreaterThan(totalDeduction);

        // payout: DR 2210 / CR 1020 for the net salary
        MvcResult paid = mockMvc.perform(post("/api/v1/hrm/payroll-runs/" + runId + "/pay")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paidAt").isNotEmpty())
                .andReturn();
        assertThat(paid.getResponse().getContentAsString()).contains("PAID");

        MvcResult entries = mockMvc.perform(get("/api/v1/accounting/journal-entries")
                        .param("search", "PAYROLL")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk()).andReturn();
        boolean foundPayout = false;
        for (JsonNode entry : objectMapper.readTree(entries.getResponse().getContentAsString())
                .path("data").path("items")) {
            if (accrualHas(entry, "2210", "debit", totalNet) && accrualHas(entry, "1020", "credit", totalNet)) {
                foundPayout = true;
            }
        }
        assertThat(foundPayout).isTrue();
    }

    @Test
    void payrollEndpointsRespectRbac() throws Exception {
        mockMvc.perform(get("/api/v1/hrm/payroll-runs"))
                .andExpect(status().isUnauthorized());
        String salesAuth = bearer("sales@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/hrm/payroll-runs").header("Authorization", salesAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // HR can generate but cannot approve (hrm:payroll:approve belongs to director/accountant)
        String hrAuth = bearer("hr@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/hrm/payroll-runs").header("Authorization", hrAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/hrm/payroll-runs/" + UUID.randomUUID() + "/approve")
                        .header("Authorization", hrAuth))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private UUID createEmployee(String hrAuth, String code, String baseSalary) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/hrm/employees")
                        .header("Authorization", hrAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeCode", code,
                                "fullName", "Le Van Cuong",
                                "email", "payroll-" + suffix().toLowerCase() + "@gnurt-erp.local",
                                "positionTitle", "Accountant",
                                "baseSalary", new BigDecimal(baseSalary)))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private JsonNode getJournal(String auth, String journalId) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/journal-entries/" + journalId)
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");
    }

    private boolean accrualHas(JsonNode journal, String accountCode, String side, BigDecimal amount) {
        for (JsonNode line : journal.path("lines")) {
            if (line.path("accountCode").asText().equals(accountCode)
                    && line.path(side).decimalValue().compareTo(amount) == 0) {
                return true;
            }
        }
        return false;
    }

    private BigDecimal amountOn(JsonNode journal, String accountCode, String side) {
        for (JsonNode line : journal.path("lines")) {
            if (line.path("accountCode").asText().equals(accountCode)) {
                return line.path(side).decimalValue();
            }
        }
        return BigDecimal.ZERO;
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
