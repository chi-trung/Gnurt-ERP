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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #110 - end-to-end document traceability graph (read-only cross-table SQL).
 */
@SpringBootTest
@AutoConfigureMockMvc
class TraceabilityGraphTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryFacade inventoryFacade;

    @Test
    void procurementChainTracesPoToGrnBillAndJournal() throws Exception {
        String adminAuth = adminAuth();
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID supplierId = createSupplier(adminAuth);
        UUID warehouseId = createWarehouse(adminAuth);

        MvcResult poCreated = mockMvc.perform(post("/api/v1/purchasing/orders")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("productId", productId, "orderedQty", 10,
                                        "unitPrice", 100, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode po = objectMapper.readTree(poCreated.getResponse().getContentAsString()).path("data");
        String poId = po.path("id").asText();
        String poLineId = po.path("lines").get(0).path("id").asText();
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/submit").header("Authorization", purchasingAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/approve").header("Authorization", directorAuth))
                .andExpect(status().isOk());

        MvcResult grnCreated = mockMvc.perform(post("/api/v1/inventory/grns")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "poId", poId,
                                "receiptDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("poLineId", poLineId, "receivedQty", 10))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode grn = objectMapper.readTree(grnCreated.getResponse().getContentAsString()).path("data");
        String grnId = grn.path("id").asText();
        mockMvc.perform(post("/api/v1/inventory/grns/" + grnId + "/confirm").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());

        MvcResult billCreated = mockMvc.perform(post("/api/v1/purchasing/bills")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "poId", poId,
                                "grnId", grnId,
                                "billDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of("productId", productId,
                                        "description", "Dell Latitude 5440", "qty", 10,
                                        "unitPrice", 100, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        String billId = objectMapper.readTree(billCreated.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/purchasing/bills/" + billId + "/post").header("Authorization", accountantAuth))
                .andExpect(status().isOk());

        JsonNode graph = traceability(directorAuth, "PO", poId);
        assertThat(graph.path("rootType").asText()).isEqualTo("PO");
        assertThat(graph.path("rootId").asText()).isEqualTo(poId);
        assertThat(entityTypes(graph.path("nodes"))).contains("PO", "GRN", "BILL", "JOURNAL");
        assertThat(edges(graph)).contains(
                "PO->GRN:RECEIVED_BY",
                "GRN->BILL:BILLED_BY",
                "BILL->JOURNAL:POSTED_TO");

        // walking up from the bill still returns the full chain (PO upstream)
        JsonNode fromBill = traceability(directorAuth, "BILL", billId);
        assertThat(fromBill.path("rootType").asText()).isEqualTo("BILL");
        assertThat(entityTypes(fromBill.path("nodes"))).contains("PO", "GRN", "BILL");
        assertThat(edges(fromBill)).contains("GRN->BILL:BILLED_BY");
    }

    @Test
    void salesChainTracesQuotationSoDoAndInvoice() throws Exception {
        String adminAuth = adminAuth();
        String salesAuth = bearer("sales@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID customerId = createCustomer(adminAuth);
        UUID warehouseId = createWarehouse(adminAuth);
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId,
                new BigDecimal("20"), new BigDecimal("100"), MovementType.IN, "TEST", null, "RCV", null, null));

        MvcResult qtCreated = mockMvc.perform(post("/api/v1/sales/quotations")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "quoteDate", LocalDate.now().toString(),
                                "validUntil", LocalDate.now().plusDays(14).toString(),
                                "lines", List.of(Map.of("productId", productId, "qty", 5,
                                        "unitPrice", 150, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        String qtId = objectMapper.readTree(qtCreated.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/sales/quotations/" + qtId + "/send").header("Authorization", salesAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sales/quotations/" + qtId + "/accept").header("Authorization", salesAuth))
                .andExpect(status().isOk());
        MvcResult soCreated = mockMvc.perform(post("/api/v1/sales/quotations/" + qtId + "/convert-to-so")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "expectedDeliveryDate", LocalDate.now().plusDays(7).toString()))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode so = objectMapper.readTree(soCreated.getResponse().getContentAsString()).path("data");
        String soId = so.path("id").asText();
        String soLineId = so.path("lines").get(0).path("id").asText();
        mockMvc.perform(post("/api/v1/sales/orders/" + soId + "/submit").header("Authorization", salesAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sales/orders/" + soId + "/approve").header("Authorization", directorAuth))
                .andExpect(status().isOk());

        MvcResult doCreated = mockMvc.perform(post("/api/v1/inventory/dos")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "soId", soId,
                                "deliveryDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("soLineId", soLineId, "deliveredQty", 5))))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode doOrder = objectMapper.readTree(doCreated.getResponse().getContentAsString()).path("data");
        String doId = doOrder.path("id").asText();
        mockMvc.perform(post("/api/v1/inventory/dos/" + doId + "/confirm").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sales/invoices")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "soId", soId,
                                "doId", doId,
                                "invoiceDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of("productId", productId,
                                        "description", "Dell Latitude 5440", "qty", 5,
                                        "unitPrice", 150, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated());

        JsonNode graph = traceability(directorAuth, "SO", soId);
        assertThat(graph.path("rootType").asText()).isEqualTo("SO");
        assertThat(entityTypes(graph.path("nodes"))).contains("QT", "SO", "DO", "INVOICE", "JOURNAL");
        assertThat(edges(graph)).contains(
                "QT->SO:CONVERTED_TO",
                "SO->DO:DELIVERED_BY",
                "DO->INVOICE:INVOICED_BY");

        // every node carries a docNo + route so the UI can navigate to it
        for (JsonNode node : graph.path("nodes")) {
            assertThat(node.path("docNo").asText()).isNotBlank();
            assertThat(node.path("route").asText()).startsWith("/");
        }
    }

    @Test
    void traceabilityValidatesInputAndRequiresAuthentication() throws Exception {
        String directorAuth = bearer("director@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/reporting/traceability")
                        .param("entityType", "SPACESHIP")
                        .param("entityId", UUID.randomUUID().toString())
                        .header("Authorization", directorAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mockMvc.perform(get("/api/v1/reporting/traceability")
                        .param("entityType", "PO")
                        .param("entityId", UUID.randomUUID().toString())
                        .header("Authorization", directorAuth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
        mockMvc.perform(get("/api/v1/reporting/traceability")
                        .param("entityType", "PO")
                        .param("entityId", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode traceability(String auth, String entityType, String entityId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/reporting/traceability")
                        .param("entityType", entityType)
                        .param("entityId", entityId)
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private List<String> entityTypes(JsonNode nodes) {
        List<String> types = new ArrayList<>();
        nodes.forEach(node -> types.add(node.path("entityType").asText()));
        return types;
    }

    private List<String> edges(JsonNode graph) {
        Map<String, String> typeById = new java.util.HashMap<>();
        graph.path("nodes").forEach(node -> typeById.put(node.path("id").asText(), node.path("entityType").asText()));
        List<String> result = new ArrayList<>();
        graph.path("edges").forEach(edge -> result.add(
                typeById.getOrDefault(edge.path("fromId").asText(), "?") + "->"
                        + typeById.getOrDefault(edge.path("toId").asText(), "?") + ":"
                        + edge.path("relation").asText()));
        return result;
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
                                "code", "WH-TRC-" + suffix(),
                                "name", "Traceability Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createSupplier(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "SUP-TRC-" + suffix(),
                                "name", "Dell Technologies Vietnam",
                                "paymentTermsDays", 30))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createCustomer(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CUS-TRC-" + suffix(),
                                "name", "Saigon Tech Solutions JSC",
                                "paymentTermsDays", 30,
                                "creditLimit", 500000000))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createProduct(String auth) throws Exception {
        MvcResult category = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-TRC-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "UTRC-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-TRC-" + suffix(),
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
