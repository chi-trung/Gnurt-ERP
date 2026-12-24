package com.gnurt.erp.modules.purchasing.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.purchasing.domain.PurchaseOrder;
import com.gnurt.erp.modules.purchasing.infrastructure.PurchaseOrderRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PurchasingPrPoTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PurchaseOrderRepository orderRepository;

    @Test
    void requisitionWorkflowAndConvertToPurchaseOrder() throws Exception {
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        UUID productId = createProduct();
        UUID supplierId = createSupplier();
        UUID warehouseId = createWarehouse();

        MvcResult created = mockMvc.perform(post("/api/v1/purchasing/requisitions")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestDate", LocalDate.now().toString(),
                                "neededDate", LocalDate.now().plusDays(7).toString(),
                                "notes", "Q1 laptop refresh",
                                "lines", List.of(Map.of(
                                        "productId", productId, "qty", 10, "estimatedPrice", 100))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.prNo").value(org.hamcrest.Matchers.startsWith("PR-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalEstimatedAmount").value(1000.0))
                .andExpect(jsonPath("$.data.requesterName").value("Purchasing Officer"))
                .andReturn();
        UUID prId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(post("/api/v1/purchasing/requisitions/" + prId + "/submit")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"));

        // purchasing cannot approve its own requisition
        mockMvc.perform(post("/api/v1/purchasing/requisitions/" + prId + "/approve")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/purchasing/requisitions/" + prId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvedBy").isNotEmpty());

        mockMvc.perform(post("/api/v1/purchasing/requisitions/" + prId + "/convert-to-po")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "expectedDate", LocalDate.now().plusDays(5).toString()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.poNo").value(org.hamcrest.Matchers.startsWith("PO-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.prId").value(prId.toString()))
                .andExpect(jsonPath("$.data.lines[0].unitPrice").value(100.0))
                .andExpect(jsonPath("$.data.lines[0].orderedQty").value(10.0));

        mockMvc.perform(get("/api/v1/purchasing/requisitions/" + prId)
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONVERTED_TO_PO"));
    }

    @Test
    void purchaseOrderTotalsStateMachineAndOptimisticLocking() throws Exception {
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        UUID productA = createProduct();
        UUID productB = createProduct();
        UUID supplierId = createSupplier();
        UUID warehouseId = createWarehouse();

        Map<String, Object> poBody = Map.of(
                "supplierId", supplierId,
                "warehouseId", warehouseId,
                "orderDate", LocalDate.now().toString(),
                "expectedDate", LocalDate.now().plusDays(10).toString(),
                "notes", "Q1 PO",
                "lines", List.of(
                        Map.of("productId", productA, "orderedQty", 10, "unitPrice", 100,
                                "discountRate", 10, "taxRate", 10),
                        Map.of("productId", productB, "orderedQty", 5, "unitPrice", 200,
                                "discountRate", 0, "taxRate", 0)));

        MvcResult created = mockMvc.perform(post("/api/v1/purchasing/orders")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(poBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.poNo").value(org.hamcrest.Matchers.startsWith("PO-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                // line A: gross 1000, discount 100, net 900, tax 90, lineTotal 990
                // line B: net 1000, tax 0, lineTotal 1000
                .andExpect(jsonPath("$.data.subtotal").value(1900.0))
                .andExpect(jsonPath("$.data.discountAmount").value(100.0))
                .andExpect(jsonPath("$.data.taxAmount").value(90.0))
                .andExpect(jsonPath("$.data.totalAmount").value(1990.0))
                .andExpect(jsonPath("$.data.version").value(0))
                .andReturn();
        UUID poId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        // stale version -> 409 OPTIMISTIC_LOCK_CONFLICT
        Map<String, Object> staleUpdate = new java.util.LinkedHashMap<>(poBody);
        staleUpdate.put("version", 5);
        mockMvc.perform(put("/api/v1/purchasing/orders/" + poId)
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(staleUpdate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("OPTIMISTIC_LOCK_CONFLICT"));

        // fresh version succeeds and bumps the version
        Map<String, Object> freshUpdate = new java.util.LinkedHashMap<>(poBody);
        freshUpdate.put("version", 0);
        freshUpdate.put("notes", "Q1 PO updated");
        mockMvc.perform(put("/api/v1/purchasing/orders/" + poId)
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(freshUpdate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.notes").value("Q1 PO updated"));

        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/submit")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"));

        // reject requires a reason
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/reject")
                        .header("Authorization", directorAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", " "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/reject")
                        .header("Authorization", directorAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Price too high"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        // rejected POs can be edited and resubmitted
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/submit")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"));

        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvedBy").isNotEmpty())
                .andExpect(jsonPath("$.data.approvedAt").isNotEmpty());

        // APPROVED POs are not editable
        mockMvc.perform(put("/api/v1/purchasing/orders/" + poId)
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(poBody)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        // a PO with confirmed receipts cannot be cancelled (GRN flow simulation)
        PurchaseOrder order = orderRepository.findWithLinesById(poId).orElseThrow();
        order.getLines().forEach(line -> line.registerReceipt(new BigDecimal("1")));
        order.refreshReceiptStatus();
        orderRepository.saveAndFlush(order);

        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/cancel")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "No longer needed"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void purchasingEndpointsRespectRbac() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/purchasing/requisitions").header("Authorization", salesAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/v1/purchasing/orders").header("Authorization", salesAuth))
                .andExpect(status().isForbidden());

        // warehouse keeper can read POs but cannot write them
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/purchasing/orders").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/purchasing/orders/" + UUID.randomUUID() + "/submit")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    // ---------------------------------------------------------------- helpers

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private UUID createWarehouse() throws Exception {
        String auth = adminAuth();
        MvcResult branches = mockMvc.perform(get("/api/v1/masterdata/branches").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        String branchId = objectMapper.readTree(branches.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/warehouses")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId,
                                "code", "WH-PO-" + suffix(),
                                "name", "Purchasing Test Warehouse"))))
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

    private UUID createProduct() throws Exception {
        String auth = adminAuth();
        MvcResult category = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "U" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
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
