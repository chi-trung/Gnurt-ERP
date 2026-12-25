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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #106 - bank statement CSV import & auto-reconciliation.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BankReconciliationTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void importStatementSuggestsMatchesAndReconcilePostsPayments() throws Exception {
        String adminAuth = adminAuth();
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");

        UUID customerId = createCustomer(adminAuth);
        UUID supplierId = createSupplier(adminAuth);

        // two posted invoices with unique totals (1000 + 10% = 1100 and 1234.5 + 10% = 1357.95)
        JsonNode invoice1 = createPostedInvoice(accountantAuth, customerId, "1000");
        JsonNode invoice2 = createPostedInvoice(accountantAuth, customerId, "1234.5");
        // a posted supplier bill (1000 + 10% = 1100)
        JsonNode bill = createPostedBill(accountantAuth, purchasingAuth, supplierId, "1000");

        String today = LocalDate.now().toString();
        String csv = String.join("\n",
                "transaction_date,reference,description,amount",
                today + "," + invoice1.path("invoiceNo").asText() + ",Customer transfer 1,1100",
                today + ",REF-" + suffix() + ",Transfer without invoice number,1357.95",
                today + "," + bill.path("billNo").asText() + ",Supplier payment,-1100",
                today + ",NOMATCH-" + suffix() + ",Bank fee,999999");

        MockMultipartFile file = new MockMultipartFile("file", "statement-" + suffix() + ".csv",
                "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        MvcResult imported = mockMvc.perform(multipart("/api/v1/accounting/bank-reconciliation/import-csv")
                        .file(file)
                        .param("accountCode", "1020")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.statementNo").value(org.hamcrest.Matchers.startsWith("BST-")))
                .andExpect(jsonPath("$.data.totalLines").value(4))
                .andExpect(jsonPath("$.data.matchedLines").value(3))
                .andReturn();
        String statementId = objectMapper.readTree(imported.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // statement list contains the new statement
        mockMvc.perform(get("/api/v1/accounting/bank-reconciliation/statements")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        MvcResult linesResult = mockMvc.perform(get("/api/v1/accounting/bank-reconciliation/statements/"
                        + statementId + "/lines")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode lines = objectMapper.readTree(linesResult.getResponse().getContentAsString()).path("data");
        assertThat(lines.size()).isEqualTo(4);

        List<String> toReconcile = new ArrayList<>();
        String unmatchedId = null;
        String invoiceNo1 = invoice1.path("invoiceNo").asText();
        String billNo = bill.path("billNo").asText();
        for (JsonNode line : lines) {
            String reference = line.path("reference").asText();
            if (reference.equals(invoiceNo1)) {
                assertThat(line.path("matchStatus").asText()).isEqualTo("SUGGESTED");
                assertThat(line.path("suggestedDocType").asText()).isEqualTo("SALES_INVOICE");
                assertThat(line.path("suggestedDocId").asText()).isEqualTo(invoice1.path("id").asText());
                assertThat(line.path("confidence").decimalValue()).isEqualByComparingTo("1.00");
                toReconcile.add(line.path("id").asText());
            } else if (reference.startsWith("REF-")) {
                assertThat(line.path("matchStatus").asText()).isEqualTo("SUGGESTED");
                assertThat(line.path("suggestedDocId").asText()).isEqualTo(invoice2.path("id").asText());
                assertThat(line.path("confidence").decimalValue()).isEqualByComparingTo("0.75");
                toReconcile.add(line.path("id").asText());
            } else if (reference.equals(billNo)) {
                assertThat(line.path("matchStatus").asText()).isEqualTo("SUGGESTED");
                assertThat(line.path("suggestedDocType").asText()).isEqualTo("SUPPLIER_BILL");
                assertThat(line.path("confidence").decimalValue()).isEqualByComparingTo("1.00");
                toReconcile.add(line.path("id").asText());
            } else if (reference.startsWith("NOMATCH-")) {
                assertThat(line.path("matchStatus").asText()).isEqualTo("UNMATCHED");
                unmatchedId = line.path("id").asText();
            }
        }
        assertThat(toReconcile).hasSize(3);
        assertThat(unmatchedId).isNotNull();

        // reconcile the 3 suggested lines -> posts 3 POSTED payments
        MvcResult reconciled = mockMvc.perform(post("/api/v1/accounting/bank-reconciliation/reconcile")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("lineIds", toReconcile))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reconciledCount").value(3))
                .andExpect(jsonPath("$.data.paymentIds.length()").value(3))
                .andReturn();
        JsonNode paymentIds = objectMapper.readTree(reconciled.getResponse().getContentAsString())
                .path("data").path("paymentIds");
        for (JsonNode paymentId : paymentIds) {
            mockMvc.perform(get("/api/v1/accounting/payments/" + paymentId.asText())
                            .header("Authorization", accountantAuth))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("POSTED"));
        }

        // the matched documents are settled
        mockMvc.perform(get("/api/v1/sales/invoices/" + invoice1.path("id").asText())
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));
        mockMvc.perform(get("/api/v1/sales/invoices/" + invoice2.path("id").asText())
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));
        mockMvc.perform(get("/api/v1/purchasing/bills/" + bill.path("id").asText())
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));

        // lines are now RECONCILED with payment ids
        MvcResult after = mockMvc.perform(get("/api/v1/accounting/bank-reconciliation/statements/"
                        + statementId + "/lines")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk()).andReturn();
        long reconciledCount = 0;
        for (JsonNode line : objectMapper.readTree(after.getResponse().getContentAsString()).path("data")) {
            if ("RECONCILED".equals(line.path("matchStatus").asText())) {
                assertThat(line.path("paymentId").isNull()).isFalse();
                reconciledCount++;
            }
        }
        assertThat(reconciledCount).isEqualTo(3);

        // an unmatched line without an override cannot be reconciled
        mockMvc.perform(post("/api/v1/accounting/bank-reconciliation/reconcile")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("lineIds", List.of(unmatchedId)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        // malformed CSV -> 400 VALIDATION_ERROR
        MockMultipartFile bad = new MockMultipartFile("file", "bad.csv", "text/csv",
                ("transaction_date,reference,description,amount\n" + today + ",REF,X,not-a-number")
                        .getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/accounting/bank-reconciliation/import-csv")
                        .file(bad)
                        .header("Authorization", accountantAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        // RBAC
        mockMvc.perform(get("/api/v1/accounting/bank-reconciliation/statements")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/accounting/bank-reconciliation/statements"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode createPostedInvoice(String accountantAuth, UUID customerId, String unitPrice) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/sales/invoices")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "invoiceDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of("description", "Dell Latitude 5440",
                                        "qty", 1, "unitPrice", new java.math.BigDecimal(unitPrice),
                                        "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode invoice = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        mockMvc.perform(post("/api/v1/sales/invoices/" + invoice.path("id").asText() + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());
        return invoice;
    }

    private JsonNode createPostedBill(String accountantAuth, String purchasingAuth, UUID supplierId,
                                      String unitPrice) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/purchasing/bills")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierInvoiceRef", "SUP-" + suffix(),
                                "supplierId", supplierId,
                                "billDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of("description", "Dell Latitude 5440",
                                        "qty", 1, "unitPrice", new java.math.BigDecimal(unitPrice),
                                        "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode bill = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        mockMvc.perform(post("/api/v1/purchasing/bills/" + bill.path("id").asText() + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());
        return bill;
    }

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private UUID createCustomer(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CUS-BR-" + suffix(),
                                "name", "Bank Reconciliation Customer",
                                "paymentTermsDays", 30,
                                "creditLimit", 500000000))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createSupplier(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "SUP-BR-" + suffix(),
                                "name", "Bank Reconciliation Supplier",
                                "paymentTermsDays", 30))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }
}
