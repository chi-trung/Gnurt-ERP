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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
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
class FinancialReportsTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void generalLedgerReturnsChronologicalRunningBalanceAndHonoursDateFilter() throws Exception {
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        String accountId = accountId(accountantAuth, "1200");

        // two postings into account 1200 (inventory): 500 then 300
        postManual(accountantAuth, List.of(
                Map.of("accountId", accountId, "debit", 500, "credit", 0),
                Map.of("accountId", accountId(accountantAuth, "2020"), "debit", 0, "credit", 500)));
        postManual(accountantAuth, List.of(
                Map.of("accountId", accountId, "debit", 300, "credit", 0),
                Map.of("accountId", accountId(accountantAuth, "2020"), "debit", 0, "credit", 300)));

        MvcResult result = mockMvc.perform(get("/api/v1/accounting/reports/general-ledger")
                        .param("accountId", accountId)
                        .param("fromDate", LocalDate.now().toString())
                        .param("toDate", LocalDate.now().toString())
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rows = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");

        assertThat(rows.size()).isGreaterThanOrEqualTo(2);
        BigDecimal running = BigDecimal.ZERO;
        LocalDate previousDate = null;
        for (JsonNode row : rows) {
            running = running.add(row.path("debit").decimalValue()).subtract(row.path("credit").decimalValue());
            assertThat(row.path("runningBalance").decimalValue()).isEqualByComparingTo(running);
            LocalDate date = LocalDate.parse(row.path("postingDate").asText());
            if (previousDate != null) {
                assertThat(date).isAfterOrEqualTo(previousDate);
            }
            previousDate = date;
            assertThat(row.path("accountCode").asText()).isEqualTo("1200");
        }

        // a date range in the future returns no rows
        mockMvc.perform(get("/api/v1/accounting/reports/general-ledger")
                        .param("accountId", accountId)
                        .param("fromDate", LocalDate.now().plusYears(5).toString())
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void profitAndLossComputesRevenueMinusCogsAndOperatingExpenses() throws Exception {
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        // revenue 1,000 and COGS 400
        postManual(accountantAuth, List.of(
                Map.of("accountId", accountId(accountantAuth, "1100"), "debit", 1100, "credit", 0),
                Map.of("accountId", accountId(accountantAuth, "4010"), "debit", 0, "credit", 1000),
                Map.of("accountId", accountId(accountantAuth, "2110"), "debit", 0, "credit", 100)));
        postManual(accountantAuth, List.of(
                Map.of("accountId", accountId(accountantAuth, "5010"), "debit", 400, "credit", 0),
                Map.of("accountId", accountId(accountantAuth, "1200"), "debit", 0, "credit", 400)));
        // operating expense 250 (general operating expense)
        postManual(accountantAuth, List.of(
                Map.of("accountId", accountId(accountantAuth, "5190"), "debit", 250, "credit", 0),
                Map.of("accountId", accountId(accountantAuth, "1010"), "debit", 0, "credit", 250)));

        MvcResult result = mockMvc.perform(get("/api/v1/accounting/reports/profit-and-loss")
                        .param("fromDate", LocalDate.now().withDayOfMonth(1).toString())
                        .param("toDate", LocalDate.now().toString())
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pl = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");

        assertThat(pl.path("revenue").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("1000"));
        assertThat(pl.path("cogs").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("400"));
        assertThat(pl.path("operatingExpenses").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("250"));
        BigDecimal expectedGross = pl.path("revenue").decimalValue()
                .subtract(pl.path("salesReturns").decimalValue())
                .subtract(pl.path("cogs").decimalValue());
        assertThat(pl.path("grossProfit").decimalValue()).isEqualByComparingTo(expectedGross);
        assertThat(pl.path("netProfit").decimalValue())
                .isEqualByComparingTo(expectedGross.subtract(pl.path("operatingExpenses").decimalValue()));
    }

    @Test
    void agingBucketsOutstandingInvoicesAndBillsByDaysPastDue() throws Exception {
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        String adminAuth = adminAuth();
        UUID customerId = createCustomer(adminAuth);
        UUID supplierId = createSupplier(adminAuth);

        // invoice due in the future (current) and invoice overdue by ~10 days (days1To30)
        postInvoice(accountantAuth, customerId, LocalDate.now().plusDays(10), 500);
        postInvoice(accountantAuth, customerId, LocalDate.now().minusDays(10), 300);
        // bill due 100 days ago → days90Plus
        postBill(accountantAuth, adminAuth, supplierId, LocalDate.now().minusDays(100), 700);

        MvcResult ar = mockMvc.perform(get("/api/v1/accounting/reports/ar-aging")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode arRows = objectMapper.readTree(ar.getResponse().getContentAsString()).path("data");
        JsonNode customerRow = null;
        for (JsonNode row : arRows) {
            if (row.path("id").asText().equals(customerId.toString())) {
                customerRow = row;
            }
        }
        assertThat(customerRow).isNotNull();
        assertThat(customerRow.path("current").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("500"));
        assertThat(customerRow.path("days1To30").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("300"));
        assertThat(customerRow.path("total").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("800"));

        MvcResult ap = mockMvc.perform(get("/api/v1/accounting/reports/ap-aging")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode apRows = objectMapper.readTree(ap.getResponse().getContentAsString()).path("data");
        JsonNode supplierRow = null;
        for (JsonNode row : apRows) {
            if (row.path("id").asText().equals(supplierId.toString())) {
                supplierRow = row;
            }
        }
        assertThat(supplierRow).isNotNull();
        assertThat(supplierRow.path("days90Plus").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("700"));
    }

    @Test
    void reportsRespectRbacAndTrialBalanceStaysBalanced() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        for (String path : List.of("trial-balance", "general-ledger", "profit-and-loss", "ar-aging", "ap-aging")) {
            mockMvc.perform(get("/api/v1/accounting/reports/" + path).header("Authorization", salesAuth))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        }

        String accountantAuth = bearer("accountant@gnurt-erp.local");
        MvcResult trial = mockMvc.perform(get("/api/v1/accounting/reports/trial-balance")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk()).andReturn();
        BigDecimal debit = BigDecimal.ZERO;
        BigDecimal credit = BigDecimal.ZERO;
        for (JsonNode row : objectMapper.readTree(trial.getResponse().getContentAsString()).path("data")) {
            debit = debit.add(row.path("totalDebit").decimalValue());
            credit = credit.add(row.path("totalCredit").decimalValue());
        }
        assertThat(debit).isEqualByComparingTo(credit);
    }

    // ---------------------------------------------------------------- helpers

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private String accountId(String auth, String code) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/masterdata/accounts").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        for (JsonNode account : objectMapper.readTree(result.getResponse().getContentAsString()).path("data")) {
            if (code.equals(account.path("code").asText())) {
                return account.path("id").asText();
            }
        }
        throw new IllegalStateException("Account not found: " + code);
    }

    private void postManual(String auth, List<Map<String, Object>> lines) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/accounting/journal-entries")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "postingDate", LocalDate.now().toString(),
                                "description", "Report test entry",
                                "lines", lines))))
                .andExpect(status().isCreated()).andReturn();
        String entryId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/accounting/journal-entries/" + entryId + "/post")
                        .header("Authorization", auth))
                .andExpect(status().isOk());
    }

    private void postInvoice(String accountantAuth, UUID customerId, LocalDate dueDate, int amount) throws Exception {
        LocalDate invoiceDate = dueDate.isBefore(LocalDate.now()) ? dueDate : LocalDate.now();
        MvcResult created = mockMvc.perform(post("/api/v1/sales/invoices")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "invoiceDate", invoiceDate.toString(),
                                "dueDate", dueDate.toString(),
                                "lines", List.of(Map.of("description", "Dell Latitude 5440",
                                        "qty", 1, "unitPrice", amount, "discountRate", 0, "taxRate", 0))))))
                .andExpect(status().isCreated()).andReturn();
        String invoiceId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/sales/invoices/" + invoiceId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());
    }

    private void postBill(String accountantAuth, String adminAuth, UUID supplierId, LocalDate dueDate,
                          int amount) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/purchasing/bills")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "billDate", "2020-01-01",
                                "dueDate", dueDate.toString(),
                                "lines", List.of(Map.of("description", "Dell Latitude 5440",
                                        "qty", 1, "unitPrice", amount, "taxRate", 0))))))
                .andExpect(status().isCreated()).andReturn();
        String billId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/purchasing/bills/" + billId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());
    }

    private UUID createCustomer(String adminAuth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CUS-" + suffix(),
                                "name", "Saigon Tech Solutions JSC",
                                "paymentTermsDays", 30,
                                "creditLimit", 500000000))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createSupplier(String adminAuth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "SUP-" + suffix(),
                                "name", "Dell Technologies Vietnam",
                                "paymentTermsDays", 30))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
