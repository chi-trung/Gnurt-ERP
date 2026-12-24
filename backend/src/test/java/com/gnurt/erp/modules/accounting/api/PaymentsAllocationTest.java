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
class PaymentsAllocationTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void arReceiptPartiallyThenFullySettlesInvoiceAndPostsJournal() throws Exception {
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        UUID customerId = createCustomer();
        UUID invoiceId = createPostedInvoice(accountantAuth, customerId, 1650);

        // partial receipt allocation of 600 via bank transfer
        UUID receipt1 = createPayment(accountantAuth, Map.of(
                "paymentType", "RECEIPT",
                "partnerType", "CUSTOMER",
                "partnerId", customerId,
                "paymentDate", LocalDate.now().toString(),
                "paymentMethod", "BANK_TRANSFER",
                "amount", 600,
                "referenceNote", "Vietcombank transfer",
                "allocations", List.of(Map.of(
                        "targetType", "SALES_INVOICE", "targetId", invoiceId, "allocatedAmount", 600))));
        mockMvc.perform(post("/api/v1/accounting/payments/" + receipt1 + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"))
                .andExpect(jsonPath("$.data.journalEntryId").isNotEmpty());

        mockMvc.perform(get("/api/v1/sales/invoices/" + invoiceId).header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.data.paidAmount").value(600.0));

        JsonNode journal1 = getJournal(accountantAuth, receipt1);
        assertThat(journal1.path("sourceType").asText()).isEqualTo("CUSTOMER_RECEIPT");
        assertThat(hasJournalLine(journal1, "1020", "debit", "600")).isTrue();
        assertThat(hasJournalLine(journal1, "1100", "credit", "600")).isTrue();

        // settle the remaining 1050 in cash → invoice PAID
        UUID receipt2 = createPayment(accountantAuth, Map.of(
                "paymentType", "RECEIPT",
                "partnerType", "CUSTOMER",
                "partnerId", customerId,
                "paymentDate", LocalDate.now().toString(),
                "paymentMethod", "CASH",
                "amount", 1050,
                "allocations", List.of(Map.of(
                        "targetType", "SALES_INVOICE", "targetId", invoiceId, "allocatedAmount", 1050))));
        mockMvc.perform(post("/api/v1/accounting/payments/" + receipt2 + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/sales/invoices/" + invoiceId).header("Authorization", accountantAuth))
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paidAmount").value(1650.0));

        JsonNode journal2 = getJournal(accountantAuth, receipt2);
        assertThat(hasJournalLine(journal2, "1010", "debit", "1050")).isTrue();

        // over-allocation against a fully paid invoice is rejected
        UUID receipt3 = createPayment(accountantAuth, Map.of(
                "paymentType", "RECEIPT",
                "partnerType", "CUSTOMER",
                "partnerId", customerId,
                "paymentDate", LocalDate.now().toString(),
                "paymentMethod", "CASH",
                "amount", 100,
                "allocations", List.of(Map.of(
                        "targetType", "SALES_INVOICE", "targetId", invoiceId, "allocatedAmount", 100))));
        mockMvc.perform(post("/api/v1/accounting/payments/" + receipt3 + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    void apPaymentPostsJournalAndUpdatesBillStatus() throws Exception {
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        UUID supplierId = createSupplier();

        MvcResult billCreated = mockMvc.perform(post("/api/v1/purchasing/bills")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "billDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of("description", "Dell Latitude 5440",
                                        "qty", 100, "unitPrice", 100, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        UUID billId = UUID.fromString(objectMapper.readTree(billCreated.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/purchasing/bills/" + billId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());

        // partial AP payment in cash: DR 2010 / CR 1010
        UUID payment1 = createPayment(accountantAuth, Map.of(
                "paymentType", "PAYMENT",
                "partnerType", "SUPPLIER",
                "partnerId", supplierId,
                "paymentDate", LocalDate.now().toString(),
                "paymentMethod", "CASH",
                "amount", 5000,
                "allocations", List.of(Map.of(
                        "targetType", "SUPPLIER_BILL", "targetId", billId, "allocatedAmount", 5000))));
        mockMvc.perform(post("/api/v1/accounting/payments/" + payment1 + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentNo").value(org.hamcrest.Matchers.startsWith("PAY-")));

        JsonNode journal = getJournal(accountantAuth, payment1);
        assertThat(journal.path("sourceType").asText()).isEqualTo("SUPPLIER_PAYMENT");
        assertThat(hasJournalLine(journal, "2010", "debit", "5000")).isTrue();
        assertThat(hasJournalLine(journal, "1010", "credit", "5000")).isTrue();

        mockMvc.perform(get("/api/v1/purchasing/bills/" + billId).header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.data.paidAmount").value(5000.0));

        // settle the remaining 6000 by bank transfer → PAID
        UUID payment2 = createPayment(accountantAuth, Map.of(
                "paymentType", "PAYMENT",
                "partnerType", "SUPPLIER",
                "partnerId", supplierId,
                "paymentDate", LocalDate.now().toString(),
                "paymentMethod", "BANK_TRANSFER",
                "amount", 6000,
                "allocations", List.of(Map.of(
                        "targetType", "SUPPLIER_BILL", "targetId", billId, "allocatedAmount", 6000))));
        mockMvc.perform(post("/api/v1/accounting/payments/" + payment2 + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/purchasing/bills/" + billId).header("Authorization", accountantAuth))
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paidAmount").value(11000.0));
    }

    @Test
    void idempotencyKeyPreventsDuplicatePayments() throws Exception {
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        UUID customerId = createCustomer();
        String key = "idem-" + UUID.randomUUID();
        Map<String, Object> body = Map.of(
                "paymentType", "RECEIPT",
                "partnerType", "CUSTOMER",
                "partnerId", customerId,
                "paymentDate", LocalDate.now().toString(),
                "paymentMethod", "BANK_TRANSFER",
                "amount", 250,
                "referenceNote", "On-account receipt");

        MvcResult first = mockMvc.perform(post("/api/v1/accounting/payments")
                        .header("Authorization", accountantAuth)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode firstData = objectMapper.readTree(first.getResponse().getContentAsString()).path("data");
        String firstId = firstData.path("id").asText();
        String paymentNo = firstData.path("paymentNo").asText();

        MvcResult replay = mockMvc.perform(post("/api/v1/accounting/payments")
                        .header("Authorization", accountantAuth)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        String replayId = objectMapper.readTree(replay.getResponse().getContentAsString())
                .path("data").path("id").asText();

        assertThat(replayId).isEqualTo(firstId);

        mockMvc.perform(get("/api/v1/accounting/payments")
                        .param("search", paymentNo)
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(firstId));
    }

    @Test
    void paymentEndpointsRespectRbac() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/accounting/payments").header("Authorization", salesAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mockMvc.perform(post("/api/v1/accounting/payments/" + UUID.randomUUID() + "/post")
                        .header("Authorization", salesAuth))
                .andExpect(status().isForbidden());

        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/accounting/payments").header("Authorization", warehouseAuth))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private UUID createPayment(String auth, Map<String, Object> body) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/accounting/payments")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        JsonNode data = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        assertThat(data.path("paymentNo").asText()).matches("(RCP|PAY)-\\d{4}-\\d{5}");
        return UUID.fromString(data.path("id").asText());
    }

    private UUID createPostedInvoice(String accountantAuth, UUID customerId, int totalAmount) throws Exception {
        BigDecimal net = new BigDecimal(totalAmount).multiply(new BigDecimal("100"))
                .divide(new BigDecimal("110"), 2, java.math.RoundingMode.HALF_UP);
        MvcResult created = mockMvc.perform(post("/api/v1/sales/invoices")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "invoiceDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of("description", "Dell Latitude 5440",
                                        "qty", 1, "unitPrice", net, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        UUID invoiceId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/sales/invoices/" + invoiceId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());
        return invoiceId;
    }

    private JsonNode getJournal(String auth, UUID paymentId) throws Exception {
        JsonNode payment = objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/payments/" + paymentId)
                        .header("Authorization", auth))
                .andReturn().getResponse().getContentAsString()).path("data");
        String journalId = payment.path("journalEntryId").asText();
        return objectMapper.readTree(mockMvc.perform(get("/api/v1/accounting/journal-entries/" + journalId)
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");
    }

    private boolean hasJournalLine(JsonNode journal, String accountCode, String side, String amount) {
        for (JsonNode line : journal.path("lines")) {
            if (line.path("accountCode").asText().equals(accountCode)
                    && line.path(side).decimalValue().compareTo(new BigDecimal(amount)) == 0) {
                return true;
            }
        }
        return false;
    }

    private UUID createCustomer() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", adminAuth())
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

    private UUID createSupplier() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", adminAuth())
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
