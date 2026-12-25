package com.gnurt.erp.modules.inventory.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.domain.MovementType;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #104 - auto-reorder scanner, idempotent open suggestions and Draft PR generation.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReorderSuggestionTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.gnurt.erp.modules.inventory.api.InventoryFacade inventoryFacade;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void scanCreatesIdempotentOpenSuggestionsAndConvertsThemToDraftPrs() throws Exception {
        String adminAuth = adminAuth();
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String salesAuth = bearer("sales@gnurt-erp.local");

        UUID warehouseId = createWarehouse(adminAuth);
        UUID productId = createProduct(adminAuth, 5);
        String sku = findProductSku(adminAuth, productId);
        // 2 on hand against a min level of 5 -> shortage
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId,
                new BigDecimal("2"), new BigDecimal("100"), MovementType.IN, "TEST", null, "RCV", null, null));

        mockMvc.perform(post("/api/v1/inventory/reorder-suggestions/scan")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.openCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        MvcResult list = mockMvc.perform(get("/api/v1/inventory/reorder-suggestions")
                        .param("status", "OPEN")
                        .param("warehouseId", warehouseId.toString())
                        .param("search", sku)
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn();
        JsonNode suggestion = objectMapper.readTree(list.getResponse().getContentAsString())
                .path("data").path("items").get(0);
        String suggestionId = suggestion.path("id").asText();
        assertThat(suggestion.path("availableQty").decimalValue()).isEqualByComparingTo("2");
        assertThat(suggestion.path("incomingPoQty").decimalValue()).isEqualByComparingTo("0");
        assertThat(suggestion.path("minStockLevel").decimalValue()).isEqualByComparingTo("5");
        // suggested = max(5 * 2 - 2, 5) = 8
        assertThat(suggestion.path("suggestedQty").decimalValue()).isEqualByComparingTo("8");
        assertThat(suggestion.path("sku").asText()).isEqualTo(sku);
        assertThat(suggestion.path("warehouseCode").asText()).isNotBlank();

        // second scan is idempotent: no duplicate OPEN row, createdCount 0
        mockMvc.perform(post("/api/v1/inventory/reorder-suggestions/scan")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdCount").value(0))
                .andExpect(jsonPath("$.data.updatedCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        mockMvc.perform(get("/api/v1/inventory/reorder-suggestions")
                        .param("status", "OPEN")
                        .param("warehouseId", warehouseId.toString())
                        .param("search", sku)
                        .header("Authorization", warehouseAuth))
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // max_stock_level overrides the default doubling formula
        UUID maxProductId = createProduct(adminAuth, 5);
        String maxSku = findProductSku(adminAuth, maxProductId);
        jdbcTemplate.update("update products set max_stock_level = 20 where id = ?", maxProductId);
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, maxProductId,
                new BigDecimal("2"), new BigDecimal("100"), MovementType.IN, "TEST", null, "RCV", null, null));
        mockMvc.perform(post("/api/v1/inventory/reorder-suggestions/scan")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/inventory/reorder-suggestions")
                        .param("status", "OPEN")
                        .param("warehouseId", warehouseId.toString())
                        .param("search", maxSku)
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].suggestedQty").value(18.0));

        // generate a Draft PR from the first suggestion and mark it CONVERTED
        MvcResult generated = mockMvc.perform(post("/api/v1/inventory/reorder-suggestions/generate-pr")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "suggestionIds", List.of(suggestionId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.convertedCount").value(1))
                .andExpect(jsonPath("$.data.createdPrNos[0]").value(org.hamcrest.Matchers.startsWith("PR-")))
                .andReturn();
        JsonNode result = objectMapper.readTree(generated.getResponse().getContentAsString()).path("data");
        String prId = result.path("createdPrIds").get(0).asText();

        mockMvc.perform(get("/api/v1/purchasing/requisitions/" + prId)
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.lines[0].qty").value(8.0));

        mockMvc.perform(get("/api/v1/inventory/reorder-suggestions")
                        .param("status", "CONVERTED")
                        .param("warehouseId", warehouseId.toString())
                        .param("search", sku)
                        .header("Authorization", warehouseAuth))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].generatedPrId").value(prId))
                .andExpect(jsonPath("$.data.items[0].generatedPrNo").value(org.hamcrest.Matchers.startsWith("PR-")));

        // converting the same (now CONVERTED) suggestion again is rejected
        mockMvc.perform(post("/api/v1/inventory/reorder-suggestions/generate-pr")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "suggestionIds", List.of(suggestionId)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        // a fresh scan re-opens the suggestion, then dismiss works once
        mockMvc.perform(post("/api/v1/inventory/reorder-suggestions/scan")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
        MvcResult reopened = mockMvc.perform(get("/api/v1/inventory/reorder-suggestions")
                        .param("status", "OPEN")
                        .param("warehouseId", warehouseId.toString())
                        .param("search", sku)
                        .header("Authorization", warehouseAuth))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn();
        String reopenedId = objectMapper.readTree(reopened.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("id").asText();
        mockMvc.perform(post("/api/v1/inventory/reorder-suggestions/" + reopenedId + "/dismiss")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Will bundle next month"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISMISSED"));
        mockMvc.perform(post("/api/v1/inventory/reorder-suggestions/" + reopenedId + "/dismiss")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isBadRequest());

        // RBAC
        mockMvc.perform(post("/api/v1/inventory/reorder-suggestions/generate-pr")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "suggestionIds", List.of(UUID.randomUUID())))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/inventory/reorder-suggestions"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- helpers

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private UUID createWarehouse(String auth) throws Exception {
        MvcResult branches = mockMvc.perform(get("/api/v1/masterdata/branches").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        String branchId = objectMapper.readTree(branches.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/warehouses")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "code", "WH-ROR-" + suffix(),
                                "name", "Reorder Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createProduct(String auth, int minStockLevel) throws Exception {
        MvcResult category = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-ROR-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "UROR-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-ROR-" + suffix(),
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

    private String findProductSku(String adminAuth, UUID productId) throws Exception {
        JsonNode items = objectMapper.readTree(mockMvc.perform(get("/api/v1/masterdata/products")
                        .param("size", "200").header("Authorization", adminAuth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("data").path("items");
        for (JsonNode item : items) {
            if (productId.toString().equals(item.path("id").asText())) {
                return item.path("sku").asText();
            }
        }
        throw new IllegalStateException("product not found in list");
    }
}
