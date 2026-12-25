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
 * Issue #101 - 3-way matching engine (PO vs GRN vs supplier bill).
 */
@SpringBootTest
@AutoConfigureMockMvc
class ThreeWayMatchTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void matchedBillPassesAndMismatchedBillIsBlockedUntilDirectorOverride() throws Exception {
        String adminAuth = adminAuth();
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID supplierId = createSupplier(adminAuth);
        UUID warehouseId = createWarehouse(adminAuth);

        JsonNode po = createApprovedPo(purchasingAuth, directorAuth, supplierId, warehouseId, productId, 10, 100);
        UUID poId = UUID.fromString(po.path("id").asText());
        String poLineId = po.path("lines").get(0).path("id").asText();
        String poNo = po.path("poNo").asText();

        MvcResult grnCreated = mockMvc.perform(post("/api/v1/inventory/grns")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "poId", poId,
                                "receiptDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("poLineId", poLineId, "receivedQty", 10))))))
                .andExpect(status().isCreated()).andReturn();
        String grnId = objectMapper.readTree(grnCreated.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/inventory/grns/" + grnId + "/confirm").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());

        // 1) exact match: 10 received, 10 billed at PO price -> MATCHED and post succeeds
        UUID matchedBillId = createBill(purchasingAuth, supplierId, poId, UUID.fromString(grnId),
                productId, new java.math.BigDecimal("10"), new java.math.BigDecimal("100"));

        mockMvc.perform(get("/api/v1/purchasing/bills/" + matchedBillId + "/three-way-match")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.billId").value(matchedBillId.toString()))
                .andExpect(jsonPath("$.data.poNo").value(poNo))
                .andExpect(jsonPath("$.data.overallStatus").value("MATCHED"))
                .andExpect(jsonPath("$.data.tolerancePct").value(2.0))
                .andExpect(jsonPath("$.data.lines[0].poQty").value(10.0))
                .andExpect(jsonPath("$.data.lines[0].grnReceivedQty").value(10.0))
                .andExpect(jsonPath("$.data.lines[0].previouslyBilledQty").value(0.0))
                .andExpect(jsonPath("$.data.lines[0].qtyVariance").value(0.0))
                .andExpect(jsonPath("$.data.lines[0].priceVariancePct").value(0.0))
                .andExpect(jsonPath("$.data.lines[0].lineStatus").value("MATCHED"));

        mockMvc.perform(post("/api/v1/purchasing/bills/" + matchedBillId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matchStatus").value("MATCHED"));

        // 2) over-billing 5 more units + a 3% price increase -> BOTH_VARIANCE (10 already billed)
        UUID mismatchBillId = createBill(purchasingAuth, supplierId, poId, UUID.fromString(grnId),
                productId, new java.math.BigDecimal("5"), new java.math.BigDecimal("103"));

        mockMvc.perform(get("/api/v1/purchasing/bills/" + mismatchBillId + "/three-way-match")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.overallStatus").value("BOTH_VARIANCE"))
                .andExpect(jsonPath("$.data.lines[0].previouslyBilledQty").value(10.0))
                .andExpect(jsonPath("$.data.lines[0].qtyVariance").value(5.0))
                .andExpect(jsonPath("$.data.lines[0].lineStatus").value("BOTH_VARIANCE"));

        // posting without override -> 422 THREE_WAY_MATCH_FAILED with line-level details
        mockMvc.perform(post("/api/v1/purchasing/bills/" + mismatchBillId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("THREE_WAY_MATCH_FAILED"))
                .andExpect(jsonPath("$.error.details[0].field").value("lines[0].qty"))
                .andExpect(jsonPath("$.error.details[1].field").value("lines[0].unitPrice"));

        // override requires a non-empty reason
        mockMvc.perform(post("/api/v1/purchasing/bills/" + mismatchBillId + "/post")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "overrideMismatch", true, "overrideReason", " "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("overrideReason"));

        // an accountant (bill:post but no bill:override) cannot force the override
        mockMvc.perform(post("/api/v1/purchasing/bills/" + mismatchBillId + "/post")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "overrideMismatch", true, "overrideReason", "not allowed"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // admin (holds purchasing:bill:override) overrides and posts the bill
        mockMvc.perform(post("/api/v1/purchasing/bills/" + mismatchBillId + "/post")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "overrideMismatch", true,
                                "overrideReason", "Director approved the 3% supplier price increase"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"))
                .andExpect(jsonPath("$.data.matchStatus").value("OVERRIDDEN"));
    }

    @Test
    void priceVarianceAloneIsDetectedAndEndpointsRequireAuthentication() throws Exception {
        String adminAuth = adminAuth();
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID supplierId = createSupplier(adminAuth);
        UUID warehouseId = createWarehouse(adminAuth);

        JsonNode po = createApprovedPo(purchasingAuth, directorAuth, supplierId, warehouseId, productId, 10, 100);
        UUID poId = UUID.fromString(po.path("id").asText());
        String poLineId = po.path("lines").get(0).path("id").asText();
        MvcResult grnCreated = mockMvc.perform(post("/api/v1/inventory/grns")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "poId", poId,
                                "receiptDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("poLineId", poLineId, "receivedQty", 10))))))
                .andExpect(status().isCreated()).andReturn();
        String grnId = objectMapper.readTree(grnCreated.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/inventory/grns/" + grnId + "/confirm").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());

        UUID priceBillId = createBill(purchasingAuth, supplierId, poId, UUID.fromString(grnId),
                productId, new java.math.BigDecimal("10"), new java.math.BigDecimal("104"));
        mockMvc.perform(get("/api/v1/purchasing/bills/" + priceBillId + "/three-way-match")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.overallStatus").value("PRICE_VARIANCE"))
                .andExpect(jsonPath("$.data.lines[0].qtyVariance").value(0.0))
                .andExpect(jsonPath("$.data.lines[0].priceVariancePct").value(4.0));

        mockMvc.perform(get("/api/v1/purchasing/bills/" + priceBillId + "/three-way-match"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/purchasing/bills/" + UUID.randomUUID() + "/three-way-match")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }

    // ---------------------------------------------------------------- helpers

    private UUID createBill(String purchasingAuth, UUID supplierId, UUID poId, UUID grnId,
                            UUID productId, java.math.BigDecimal qty, java.math.BigDecimal unitPrice) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/purchasing/bills")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierInvoiceRef", "SUP-INV-" + suffix(),
                                "supplierId", supplierId,
                                "poId", poId,
                                "grnId", grnId,
                                "billDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of(
                                        "productId", productId,
                                        "description", "Dell Latitude 5440",
                                        "qty", qty, "unitPrice", unitPrice, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private JsonNode createApprovedPo(String purchasingAuth, String directorAuth, UUID supplierId,
                                      UUID warehouseId, UUID productId, int qty, int unitPrice) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/purchasing/orders")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "expectedDate", LocalDate.now().plusDays(7).toString(),
                                "lines", List.of(Map.of("productId", productId, "orderedQty", qty,
                                        "unitPrice", unitPrice, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode data = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        UUID poId = UUID.fromString(data.path("id").asText());
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/submit")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk());
        MvcResult approved = mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(approved.getResponse().getContentAsString()).path("data");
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
                                "code", "WH-3WM-" + suffix(),
                                "name", "3-Way Match Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createSupplier(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "SUP-3WM-" + suffix(),
                                "name", "Dell Technologies Vietnam",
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
                                "code", "CAT-3WM-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "U3WM-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-3WM-" + suffix(),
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
