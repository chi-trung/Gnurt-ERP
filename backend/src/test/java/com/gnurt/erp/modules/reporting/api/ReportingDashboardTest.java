package com.gnurt.erp.modules.reporting.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.domain.MovementType;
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
class ReportingDashboardTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryFacade inventoryFacade;

    @Test
    void dashboardAggregatesLiveRevenueArLowStockOverdueAndPendingApprovals() throws Exception {
        String adminAuth = adminAuth();
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");

        UUID warehouseId = createWarehouse(adminAuth);
        UUID customerId = createCustomer(adminAuth);
        UUID productId = createProduct(adminAuth, 5);
        // stock 2 < min 5 → low stock alert
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId,
                new BigDecimal("2"), new BigDecimal("100"), MovementType.IN, "TEST", null, "RCV", null, null));

        // invoice posted today: net 1000, VAT 100, total 1100 (due in the future)
        LocalDate today = LocalDate.now();
        createPostedInvoice(accountantAuth, customerId, today, today.plusDays(15), "1000", "100");
        // overdue invoice: due yesterday
        String overdueNo = createPostedInvoice(accountantAuth, customerId,
                today.minusDays(5), today.minusDays(1), "500", "50");

        // pending PR so the approvals counter is at least 1
        MvcResult pr = mockMvc.perform(post("/api/v1/purchasing/requisitions")
                        .header("Authorization", bearer("purchasing@gnurt-erp.local"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestDate", today.toString(),
                                "lines", List.of(Map.of("productId", productId, "qty", 5,
                                        "estimatedPrice", 100))))))
                .andExpect(status().isCreated()).andReturn();
        String prId = objectMapper.readTree(pr.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/purchasing/requisitions/" + prId + "/submit")
                        .header("Authorization", bearer("purchasing@gnurt-erp.local")))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(get("/api/v1/reporting/dashboard/summary")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode summary = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");

        assertThat(summary.path("revenueMtd").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("1500"));
        assertThat(summary.path("arTotal").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("1650"));
        assertThat(summary.path("grossProfitMtd").decimalValue()).isEqualByComparingTo(
                summary.path("revenueMtd").decimalValue().subtract(summary.path("cogsMtd").decimalValue()));
        assertThat(summary.path("lowStockCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(summary.path("overdueArCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(summary.path("pendingApprovalsCount").asInt()).isGreaterThanOrEqualTo(1);

        boolean hasLowStockAlert = false;
        for (JsonNode alert : summary.path("lowStockAlerts")) {
            if (alert.path("productName").asText().equals("Dell Latitude 5440")
                    && alert.path("availableQty").decimalValue().compareTo(new BigDecimal("2")) == 0) {
                hasLowStockAlert = true;
            }
        }
        assertThat(hasLowStockAlert).isTrue();

        boolean hasOverdue = false;
        for (JsonNode invoice : summary.path("overdueInvoices")) {
            if (invoice.path("invoiceNo").asText().equals(overdueNo)) {
                hasOverdue = true;
                assertThat(invoice.path("daysOverdue").asInt()).isGreaterThanOrEqualTo(1);
                assertThat(invoice.path("outstandingAmount").decimalValue()).isEqualByComparingTo("550");
            }
        }
        assertThat(hasOverdue).isTrue();
    }

    @Test
    void dashboardIsAvailableToAllRolesAndRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/reporting/dashboard/summary"))
                .andExpect(status().isUnauthorized());

        String salesAuth = bearer("sales@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/reporting/dashboard/summary").header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revenueMtd").exists())
                .andExpect(jsonPath("$.data.lowStockAlerts").isArray())
                .andExpect(jsonPath("$.data.overdueInvoices").isArray());
    }

    // ---------------------------------------------------------------- helpers

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private String createPostedInvoice(String accountantAuth, UUID customerId, LocalDate invoiceDate,
                                       LocalDate dueDate, String unitPrice, String taxAmount) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/sales/invoices")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "invoiceDate", invoiceDate.toString(),
                                "dueDate", dueDate.toString(),
                                "lines", List.of(Map.of("description", "Dell Latitude 5440",
                                        "qty", 1, "unitPrice", new BigDecimal(unitPrice),
                                        "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode data = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        String invoiceId = data.path("id").asText();
        mockMvc.perform(post("/api/v1/sales/invoices/" + invoiceId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk());
        return data.path("invoiceNo").asText();
    }

    private UUID createWarehouse(String adminAuth) throws Exception {
        MvcResult branches = mockMvc.perform(get("/api/v1/masterdata/branches").header("Authorization", adminAuth))
                .andExpect(status().isOk()).andReturn();
        String branchId = objectMapper.readTree(branches.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/warehouses")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "code", "WH-RPT-" + suffix(),
                                "name", "Reporting Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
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

    private UUID createProduct(String adminAuth, int minStockLevel) throws Exception {
        MvcResult category = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "U" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-" + suffix(),
                                "name", "Dell Latitude 5440",
                                "categoryId", categoryId,
                                "uomId", uomId,
                                "standardCost", 100,
                                "salePrice", 150,
                                "minStockLevel", minStockLevel))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(product.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
