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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ApprovalsInboxTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryFacade inventoryFacade;

    @Test
    void inboxAggregatesPendingDocumentsAndFiltersByApprovePermissions() throws Exception {
        String adminAuth = adminAuth();
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String salesAuth = bearer("sales@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        UUID warehouseId = createWarehouse(adminAuth);
        UUID customerId = createCustomer(adminAuth);
        UUID supplierId = createSupplier(adminAuth);
        UUID productId = createProduct(adminAuth);
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId,
                new BigDecimal("10"), new BigDecimal("100"), MovementType.IN, "TEST", null, "RCV", null, null));

        // pending PR
        String prNo = docNoFrom(createPending("/api/v1/purchasing/requisitions", purchasingAuth, Map.of(
                "requestDate", LocalDate.now().toString(),
                "lines", List.of(Map.of("productId", productId, "qty", 5, "estimatedPrice", 100))), "submit"));
        // pending PO
        String poNo = docNoFrom(createPending("/api/v1/purchasing/orders", purchasingAuth, Map.of(
                "supplierId", supplierId,
                "warehouseId", warehouseId,
                "orderDate", LocalDate.now().toString(),
                "lines", List.of(Map.of("productId", productId, "orderedQty", 4, "unitPrice", 120,
                        "discountRate", 0, "taxRate", 0))), "submit"));
        // pending SO
        String soNo = docNoFrom(createPending("/api/v1/sales/orders", salesAuth, Map.of(
                "customerId", customerId,
                "warehouseId", warehouseId,
                "orderDate", LocalDate.now().toString(),
                "lines", List.of(Map.of("productId", productId, "orderedQty", 2, "unitPrice", 150,
                        "discountRate", 0, "taxRate", 0))), "submit"));
        // pending stock adjustment
        String adjNo = docNoFrom(createPending("/api/v1/inventory/adjustments", warehouseAuth, Map.of(
                "warehouseId", warehouseId,
                "adjustmentDate", LocalDate.now().toString(),
                "reason", "Count reconciliation",
                "lines", List.of(Map.of("productId", productId, "countedQty", 8))), "submit"));

        // director can approve all four document types
        JsonNode directorItems = pendingItems(directorAuth);
        assertThat(hasItem(directorItems, "PR", prNo)).isTrue();
        assertThat(hasItem(directorItems, "PO", poNo)).isTrue();
        assertThat(hasItem(directorItems, "SO", soNo)).isTrue();
        assertThat(hasItem(directorItems, "STOCK_ADJUSTMENT", adjNo)).isTrue();

        for (JsonNode item : directorItems) {
            if (prNo.equals(item.path("docNo").asText())) {
                assertThat(item.path("docType").asText()).isEqualTo("PR");
                assertThat(item.path("requesterOrPartner").asText()).isEqualTo("Purchasing Officer");
                assertThat(item.path("amount").decimalValue()).isEqualByComparingTo("500");
                assertThat(item.path("status").asText()).isEqualTo("PENDING_APPROVAL");
                assertThat(item.path("submittedDate").asText()).isNotEmpty();
            }
        }

        // accountant may approve adjustments only — no PR/PO/SO in the list
        JsonNode accountantItems = pendingItems(accountantAuth);
        assertThat(hasItem(accountantItems, "STOCK_ADJUSTMENT", adjNo)).isTrue();
        assertThat(hasItem(accountantItems, "PR", prNo)).isFalse();
        assertThat(hasItem(accountantItems, "PO", poNo)).isFalse();
        assertThat(hasItem(accountantItems, "SO", soNo)).isFalse();

        // sales has no approve authorities → empty inbox
        JsonNode salesItems = pendingItems(salesAuth);
        assertThat(salesItems.size()).isZero();

        // requires authentication
        mockMvc.perform(get("/api/v1/reporting/approvals/pending"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode pendingItems(String auth) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/reporting/approvals/pending")
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private boolean hasItem(JsonNode items, String docType, String docNo) {
        for (JsonNode item : items) {
            if (docType.equals(item.path("docType").asText()) && docNo.equals(item.path("docNo").asText())) {
                return true;
            }
        }
        return false;
    }

    private MvcResult createPending(String path, String auth, Map<String, Object> body, String action) throws Exception {
        MvcResult created = mockMvc.perform(post(path)
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn();
        String id = objectMapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asText();
        MvcResult submitted = mockMvc.perform(post(path + "/" + id + "/" + action)
                        .header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        return submitted;
    }

    private String docNoFrom(MvcResult submitted) throws Exception {
        JsonNode data = objectMapper.readTree(submitted.getResponse().getContentAsString()).path("data");
        for (String field : List.of("prNo", "poNo", "soNo", "adjustmentNo")) {
            if (data.hasNonNull(field)) {
                return data.path(field).asText();
            }
        }
        throw new IllegalStateException("No document number in response");
    }

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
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
                                "code", "WH-APR-" + suffix(),
                                "name", "Approvals Test Warehouse"))))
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

    private UUID createProduct(String adminAuth) throws Exception {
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
                                "minStockLevel", 2))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(product.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
