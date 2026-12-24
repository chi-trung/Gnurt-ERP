package com.gnurt.erp.modules.sales.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.inventory.infrastructure.StockBalanceRepository;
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
class SalesQtSoTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryFacade inventoryFacade;

    @Autowired
    private StockBalanceRepository balanceRepository;

    @Test
    void quotationWorkflowConvertsToSalesOrder() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        UUID customerId = createCustomer("500000000");
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();

        MvcResult created = mockMvc.perform(post("/api/v1/sales/quotations")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "quoteDate", LocalDate.now().toString(),
                                "validUntil", LocalDate.now().plusDays(14).toString(),
                                "lines", List.of(Map.of(
                                        "productId", productId, "qty", 10, "unitPrice", 150,
                                        "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.qtNo").value(org.hamcrest.Matchers.startsWith("QT-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalAmount").value(1650.0))
                .andExpect(jsonPath("$.data.customerName").isNotEmpty())
                .andReturn();
        UUID quotationId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(post("/api/v1/sales/quotations/" + quotationId + "/send")
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SENT"));

        // cannot convert before acceptance
        mockMvc.perform(post("/api/v1/sales/quotations/" + quotationId + "/convert-to-so")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("warehouseId", warehouseId))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        mockMvc.perform(post("/api/v1/sales/quotations/" + quotationId + "/accept")
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        mockMvc.perform(post("/api/v1/sales/quotations/" + quotationId + "/convert-to-so")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "expectedDeliveryDate", LocalDate.now().plusDays(7).toString()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.soNo").value(org.hamcrest.Matchers.startsWith("SO-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.qtId").value(quotationId.toString()))
                .andExpect(jsonPath("$.data.totalAmount").value(1650.0))
                .andExpect(jsonPath("$.data.lines[0].orderedQty").value(10.0));

        mockMvc.perform(get("/api/v1/sales/quotations/" + quotationId).header("Authorization", salesAuth))
                .andExpect(jsonPath("$.data.status").value("CONVERTED_TO_SO"));
    }

    @Test
    void creditLimitBlocksSalesOrderApproval() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        UUID customerId = createCustomer("1000");
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        receiveStock(warehouseId, productId, "50");

        UUID orderId = createSalesOrder(salesAuth, customerId, warehouseId, productId, 10, 150);
        mockMvc.perform(post("/api/v1/sales/orders/" + orderId + "/submit").header("Authorization", salesAuth))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sales/orders/" + orderId + "/approve").header("Authorization", directorAuth))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("CREDIT_LIMIT_EXCEEDED"));

        mockMvc.perform(get("/api/v1/sales/orders/" + orderId).header("Authorization", salesAuth))
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"));
        assertThat(balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow()
                .getReservedQty()).isEqualByComparingTo("0");
    }

    @Test
    void approvalReservesStockAndCancellingReleasesIt() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        UUID customerId = createCustomer("500000000");
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        receiveStock(warehouseId, productId, "20");

        UUID orderId = createSalesOrder(salesAuth, customerId, warehouseId, productId, 5, 150);
        mockMvc.perform(post("/api/v1/sales/orders/" + orderId + "/submit").header("Authorization", salesAuth))
                .andExpect(status().isOk());

        // sales cannot approve
        mockMvc.perform(post("/api/v1/sales/orders/" + orderId + "/approve").header("Authorization", salesAuth))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/sales/orders/" + orderId + "/approve").header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.lines[0].reservedQty").value(5.0))
                .andExpect(jsonPath("$.data.approvedBy").isNotEmpty());

        var balance = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(balance.getReservedQty()).isEqualByComparingTo("5");
        assertThat(balance.availableQty()).isEqualByComparingTo("15");

        // cancel with reason releases the reservation
        mockMvc.perform(post("/api/v1/sales/orders/" + orderId + "/cancel")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Customer cancelled"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        var afterCancel = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(afterCancel.getReservedQty()).isEqualByComparingTo("0");
        assertThat(afterCancel.availableQty()).isEqualByComparingTo("20");

        mockMvc.perform(get("/api/v1/sales/orders").param("search", "SO-").header("Authorization", salesAuth))
                .andExpect(status().isOk());
    }

    @Test
    void insufficientStockRollsBackApproval() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        UUID customerId = createCustomer("500000000");
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        receiveStock(warehouseId, productId, "2");

        UUID orderId = createSalesOrder(salesAuth, customerId, warehouseId, productId, 5, 150);
        mockMvc.perform(post("/api/v1/sales/orders/" + orderId + "/submit").header("Authorization", salesAuth))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sales/orders/" + orderId + "/approve").header("Authorization", directorAuth))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_STOCK"));

        mockMvc.perform(get("/api/v1/sales/orders/" + orderId).header("Authorization", salesAuth))
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.data.lines[0].reservedQty").value(0.0));
        assertThat(balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow()
                .getReservedQty()).isEqualByComparingTo("0");
    }

    @Test
    void salesResponsesOmitCostFieldsAndRespectRbac() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        UUID customerId = createCustomer("500000000");
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        createSalesOrder(salesAuth, customerId, warehouseId, productId, 1, 150);

        String listBody = mockMvc.perform(get("/api/v1/sales/orders").header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(listBody).doesNotContain("costPrice")
                .doesNotContain("movingAvgCost")
                .doesNotContain("grossMargin")
                .doesNotContain("standardCost");

        // warehouse keeper can read sales orders (sales:order:read) but cannot create one
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/sales/orders").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sales/orders/" + UUID.randomUUID() + "/submit")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private UUID createSalesOrder(String salesAuth, UUID customerId, UUID warehouseId, UUID productId,
                                  int qty, int unitPrice) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/sales/orders")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of(
                                        "productId", productId, "orderedQty", qty, "unitPrice", unitPrice,
                                        "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.soNo").value(org.hamcrest.Matchers.startsWith("SO-")))
                .andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private void receiveStock(UUID warehouseId, UUID productId, String qty) {
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId, new BigDecimal(qty),
                new BigDecimal("100"), MovementType.IN, "TEST", null, "RCV", null, null));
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
                                "code", "WH-SO-" + suffix(),
                                "name", "Sales Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createCustomer(String creditLimit) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", adminAuth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CUS-" + suffix(),
                                "name", "Saigon Tech Solutions JSC",
                                "paymentTermsDays", 30,
                                "creditLimit", new BigDecimal(creditLimit)))))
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
