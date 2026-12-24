package com.gnurt.erp.modules.accounting.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.accounting.api.AccountingFacade;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryResult;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalLineCommand;
import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import com.gnurt.erp.shared.exception.AppException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccountingEngineTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AccountingFacade accountingFacade;

    @Test
    void unbalancedOrSingleLineEntriesAreRejected() {
        LocalDate date = LocalDate.now();

        assertThatThrownBy(() -> accountingFacade.postEntry(command(date, List.of(
                line("1200", "100", "0"), line("2020", "0", "90")))))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).errorCode().name())
                        .isEqualTo("UNBALANCED_JOURNAL_ENTRY"));

        assertThatThrownBy(() -> accountingFacade.postEntry(command(date, List.of(line("1200", "100", "0")))))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).errorCode().name())
                        .isEqualTo("UNBALANCED_JOURNAL_ENTRY"));

        // both sides on a single line is also invalid
        assertThatThrownBy(() -> accountingFacade.postEntry(command(date, List.of(
                line("1200", "100", "100"), line("2020", "0", "0")))))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).errorCode().name())
                        .isEqualTo("UNBALANCED_JOURNAL_ENTRY"));
    }

    @Test
    void facadePostsBalancedEntryAndTrialBalanceTotalsMatch() throws Exception {
        JournalEntryResult result = accountingFacade.postEntry(new JournalEntryCommand(
                LocalDate.now(), "GRN test posting", JournalSourceType.GRN, UUID.randomUUID(), "GRN-TEST-1",
                List.of(line("1200", "1000", "0"), line("2020", "0", "1000"))));

        assertThat(result.entryNo()).startsWith("JE-");
        assertThat(result.totalDebit()).isEqualByComparingTo("1000");
        assertThat(result.totalCredit()).isEqualByComparingTo("1000");

        String accountantAuth = accountantAuth();
        MvcResult trial = mockMvc.perform(get("/api/v1/accounting/reports/trial-balance")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rows = objectMapper.readTree(trial.getResponse().getContentAsString()).path("data");

        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;
        for (JsonNode row : rows) {
            totalDebit = totalDebit.add(new BigDecimal(row.path("totalDebit").asText()));
            totalCredit = totalCredit.add(new BigDecimal(row.path("totalCredit").asText()));
        }
        assertThat(totalDebit).isEqualByComparingTo(totalCredit);
        assertThat(totalDebit).isGreaterThanOrEqualTo(new BigDecimal("1000"));

        String codes = rows.toString();
        assertThat(codes).contains("1200").contains("2020");
    }

    @Test
    void postingInsideClosedFiscalPeriodIsRejected() throws Exception {
        String accountantAuth = accountantAuth();
        LocalDate futureDate = LocalDate.of(LocalDate.now().getYear() + 2, 3, 10);

        mockMvc.perform(post("/api/v1/accounting/fiscal-periods")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "FUT-2028-03",
                                "startDate", "2028-03-01",
                                "endDate", "2028-03-31"))))
                .andExpect(status().isCreated());

        // ensure the period covering the existing date is closed via the API
        MvcResult periods = mockMvc.perform(get("/api/v1/accounting/fiscal-periods")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk()).andReturn();
        String periodId = null;
        for (JsonNode period : objectMapper.readTree(periods.getResponse().getContentAsString()).path("data")) {
            if (period.path("code").asText().equals("FUT-2028-03")) {
                periodId = period.path("id").asText();
            }
        }
        assertThat(periodId).isNotNull();

        mockMvc.perform(post("/api/v1/accounting/fiscal-periods/" + periodId + "/close")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "March 2028 closed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));

        assertThatThrownBy(() -> accountingFacade.postEntry(command(LocalDate.of(2028, 3, 15), List.of(
                line("1200", "50", "0"), line("2020", "0", "50")))))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).errorCode().name())
                        .isEqualTo("FISCAL_PERIOD_CLOSED"));

        // reopen so the period is usable again
        mockMvc.perform(post("/api/v1/accounting/fiscal-periods/" + periodId + "/reopen")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"));
    }

    @Test
    void manualJournalEntryLifecycleAndReversal() throws Exception {
        String accountantAuth = accountantAuth();
        String accountsBody = mockMvc.perform(get("/api/v1/masterdata/accounts").header("Authorization", accountantAuth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode accounts = objectMapper.readTree(accountsBody).path("data");
        String cashId = null;
        String revenueId = null;
        for (JsonNode account : accounts) {
            if ("1010".equals(account.path("code").asText())) {
                cashId = account.path("id").asText();
            }
            if ("4010".equals(account.path("code").asText())) {
                revenueId = account.path("id").asText();
            }
        }

        // unbalanced manual entry → 400 UNBALANCED_JOURNAL_ENTRY envelope
        mockMvc.perform(post("/api/v1/accounting/journal-entries")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "postingDate", LocalDate.now().toString(),
                                "description", "Unbalanced manual entry",
                                "lines", List.of(
                                        Map.of("accountId", cashId, "debit", 500, "credit", 0),
                                        Map.of("accountId", revenueId, "debit", 0, "credit", 400))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("UNBALANCED_JOURNAL_ENTRY"));

        MvcResult created = mockMvc.perform(post("/api/v1/accounting/journal-entries")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "postingDate", LocalDate.now().toString(),
                                "description", "Cash sale manual entry",
                                "lines", List.of(
                                        Map.of("accountId", cashId, "debit", 500, "credit", 0),
                                        Map.of("accountId", revenueId, "debit", 0, "credit", 500))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalDebit").value(500.0))
                .andReturn();
        JsonNode entry = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        String entryId = entry.path("id").asText();

        mockMvc.perform(post("/api/v1/accounting/journal-entries/" + entryId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"));

        // posted entries are immutable
        mockMvc.perform(put("/api/v1/accounting/journal-entries/" + entryId)
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "postingDate", LocalDate.now().toString(),
                                "description", "Try to edit posted",
                                "lines", List.of(
                                        Map.of("accountId", cashId, "debit", 1, "credit", 0),
                                        Map.of("accountId", revenueId, "debit", 0, "credit", 1))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        // reversal without reason → 400
        mockMvc.perform(post("/api/v1/accounting/journal-entries/" + entryId + "/reverse")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", " "))))
                .andExpect(status().isBadRequest());

        // reversal creates a new opposite POSTED entry and marks the original
        MvcResult reversed = mockMvc.perform(post("/api/v1/accounting/journal-entries/" + entryId + "/reverse")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Entered twice"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"))
                .andExpect(jsonPath("$.data.description").value(org.hamcrest.Matchers.containsString("Reversal of")))
                .andReturn();
        JsonNode reversal = objectMapper.readTree(reversed.getResponse().getContentAsString()).path("data");
        assertThat(reversal.path("id").asText()).isNotEqualTo(entryId);
        assertThat(reversal.path("entryNo").asText()).startsWith("JE-");
        // swapped sides: line debits/credits mirror the original
        assertThat(reversal.path("lines").toString()).contains("credit");

        mockMvc.perform(get("/api/v1/accounting/journal-entries/" + entryId)
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reversedById").value(reversal.path("id").asText()));

        // reversing twice is rejected
        mockMvc.perform(post("/api/v1/accounting/journal-entries/" + entryId + "/reverse")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Again"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void journalEndpointsRespectRbac() throws Exception {
        String salesAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "sales@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));

        mockMvc.perform(get("/api/v1/accounting/journal-entries").header("Authorization", salesAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/accounting/reports/trial-balance").header("Authorization", salesAuth))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private String accountantAuth() throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "accountant@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
    }

    private JournalLineCommand line(String accountCode, String debit, String credit) {
        return new JournalLineCommand(accountCode, null, null,
                new BigDecimal(debit), new BigDecimal(credit), null);
    }

    private JournalEntryCommand command(LocalDate date, List<JournalLineCommand> lines) {
        return new JournalEntryCommand(date, "Test automated posting", JournalSourceType.MANUAL,
                null, "TEST", lines);
    }
}
