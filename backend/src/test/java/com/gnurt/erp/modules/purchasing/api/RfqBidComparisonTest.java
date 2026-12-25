package com.gnurt.erp.modules.purchasing.api;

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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #102 - RFQ & supplier bid comparison matrix + 1-click award to a Draft PO.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RfqBidComparisonTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void createRfqSubmitBidsCompareAndAwardWinnerIntoDraftPo() throws Exception {
        String adminAuth = adminAuth();
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String salesAuth = bearer("sales@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID supplierA = createSupplier(adminAuth);
        UUID supplierB = createSupplier(adminAuth);
        UUID warehouseId = createWarehouse(adminAuth);

        MvcResult rfqCreated = mockMvc.perform(post("/api/v1/purchasing/rfqs")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Q4 laptop refresh",
                                "deadlineDate", LocalDate.now().plusDays(5).toString(),
                                "notes", "Two suppliers invited",
                                "lines", List.of(Map.of("productId", productId, "qty", 10))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.rfqNo").value(org.hamcrest.Matchers.startsWith("RFQ-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.lineCount").value(1))
                .andReturn();
        JsonNode rfq = objectMapper.readTree(rfqCreated.getResponse().getContentAsString()).path("data");
        String rfqId = rfq.path("id").asText();
        String rfqLineId = rfq.path("lines").get(0).path("id").asText();

        // bid A: cheap but slow (100 x 10, lead 10 days, VAT 10%)
        MvcResult bidA = mockMvc.perform(post("/api/v1/purchasing/rfqs/" + rfqId + "/bids")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierA,
                                "leadTimeDays", 10,
                                "paymentTerms", "NET 30",
                                "lines", List.of(Map.of("rfqLineId", rfqLineId,
                                        "unitPrice", 100, "taxRate", 10))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalAmount").value(1100.0))
                .andExpect(jsonPath("$.data.isLowestTotal").value(true))
                .andReturn();
        String bidAId = objectMapper.readTree(bidA.getResponse().getContentAsString()).path("data").path("id").asText();

        // bid B: more expensive but fast (110 x 10, lead 2 days, VAT 10%)
        MvcResult bidB = mockMvc.perform(post("/api/v1/purchasing/rfqs/" + rfqId + "/bids")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierB,
                                "leadTimeDays", 2,
                                "lines", List.of(Map.of("rfqLineId", rfqLineId,
                                        "unitPrice", 110, "taxRate", 10))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.isShortestLeadTime").value(true))
                .andReturn();
        String bidBId = objectMapper.readTree(bidB.getResponse().getContentAsString()).path("data").path("id").asText();

        // RFQ auto-opened after the first bid
        mockMvc.perform(get("/api/v1/purchasing/rfqs/" + rfqId).header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andExpect(jsonPath("$.data.bidCount").value(2))
                .andExpect(jsonPath("$.data.bids.length()").value(2));

        MvcResult comparisonResult = mockMvc.perform(get("/api/v1/purchasing/rfqs/" + rfqId + "/comparison")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rfqId").value(rfqId))
                .andExpect(jsonPath("$.data.lowestBidId").value(bidAId))
                .andExpect(jsonPath("$.data.shortestLeadTimeBidId").value(bidBId))
                .andExpect(jsonPath("$.data.lines[0].lowestUnitPrice").value(100.0))
                .andReturn();
        JsonNode comparison = objectMapper.readTree(comparisonResult.getResponse().getContentAsString())
                .path("data");
        assertThat(comparison.path("recommendedBidId").asText()).isIn(bidAId, bidBId);
        assertThat(comparison.path("bids").size()).isEqualTo(2);
        boolean sawLowestCell = false;
        for (JsonNode cell : comparison.path("lines").get(0).path("cells")) {
            if (cell.path("bidId").asText().equals(bidAId)) {
                assertThat(cell.path("isLowestUnitPrice").asBoolean()).isTrue();
                sawLowestCell = true;
            }
            if (cell.path("bidId").asText().equals(bidBId)) {
                assertThat(cell.path("isLowestUnitPrice").asBoolean()).isFalse();
            }
        }
        assertThat(sawLowestCell).isTrue();
        assertThat(comparison.path("bids").get(0).path("score").isNumber()).isTrue();

        // list endpoint
        mockMvc.perform(get("/api/v1/purchasing/rfqs")
                        .param("search", "Q4 laptop")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // award the cheapest bid -> creates a Draft PO atomically
        MvcResult awarded = mockMvc.perform(post("/api/v1/purchasing/rfqs/" + rfqId + "/award")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bidId", bidAId, "warehouseId", warehouseId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("AWARDED"))
                .andExpect(jsonPath("$.data.bidId").value(bidAId))
                .andExpect(jsonPath("$.data.poNo").value(org.hamcrest.Matchers.startsWith("PO-")))
                .andReturn();
        JsonNode award = objectMapper.readTree(awarded.getResponse().getContentAsString()).path("data");
        String poId = award.path("poId").asText();

        mockMvc.perform(get("/api/v1/purchasing/orders/" + poId).header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalAmount").value(1100.0))
                .andExpect(jsonPath("$.data.supplierId").value(supplierA.toString()));

        // awarded RFQ rejects further bids and a second award
        mockMvc.perform(post("/api/v1/purchasing/rfqs/" + rfqId + "/bids")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierA, "leadTimeDays", 1,
                                "lines", List.of(Map.of("rfqLineId", rfqLineId, "unitPrice", 90))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        // RBAC + not found
        mockMvc.perform(post("/api/v1/purchasing/rfqs")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Forbidden", "deadlineDate", LocalDate.now().plusDays(1).toString(),
                                "lines", List.of(Map.of("productId", productId, "qty", 1))))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/purchasing/rfqs/" + UUID.randomUUID())
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
        mockMvc.perform(get("/api/v1/purchasing/rfqs"))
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
                                "code", "WH-RFQ-" + suffix(),
                                "name", "RFQ Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createSupplier(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "SUP-RFQ-" + suffix(),
                                "name", "RFQ Supplier " + suffix(),
                                "paymentTermsDays", 30))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createProduct(String auth) throws Exception {
        MvcResult category = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-RFQ-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "URFQ-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-RFQ-" + suffix(),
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
}
