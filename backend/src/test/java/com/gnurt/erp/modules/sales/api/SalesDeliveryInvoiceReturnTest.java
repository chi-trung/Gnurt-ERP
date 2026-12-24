package com.gnurt.erp.modules.sales.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.inventory.infrastructure.StockBalanceRepository;
import com.gnurt.erp.modules.inventory.infrastructure.StockLedgerRepository;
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
class SalesDeliveryInvoiceReturnTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryFacade inventoryFacade;

    @Autowired
    private StockBalanceRepository balanceRepository;

    @Autowired
    private StockLedgerRepository ledgerRepository;

    @Test
    void deliveryConfirmIssuesReservedStockStampsMacAndPostsCogs() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        UUID customerId = createCustomer();
        receiveStock(warehouseId, productId, "20", "100");

        MvcResult soCreated = mockMvc.perform(post("/api/v1/sales/orders")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("productId", productId, "orderedQty", 10,
                                        "unitPrice", 150, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        UUID soId = UUID.fromString(objectMapper.readTree(soCreated.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/sales/orders/" + soId + "/submit").header("Authorization", salesAuth))
                .andExpect(status().isOk());
        MvcResult approved = mockMvc.perform(post("/api/v1/sales/orders/" + soId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk()).andReturn();
        String soLineId = objectMapper.readTree(approved.getResponse().getContentAsString())
                .path("data").path("lines").get(0).path("id").asText();

        // first partial delivery of 4 units
        MvcResult do1 = createDelivery(warehouseAuth, soId, soLineId, 4);
        UUID do1Id = UUID.fromString(objectMapper.readTree(do1.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/inventory/dos/" + do1Id + "/confirm")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(get("/api/v1/sales/orders/" + soId).header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_DELIVERED"))
                .andExpect(jsonPath("$.data.lines[0].deliveredQty").value(4.0))
                .andExpect(jsonPath("$.data.lines[0].reservedQty").value(6.0));

        var balance = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(balance.getOnHandQty()).isEqualByComparingTo("16");
        assertThat(balance.getReservedQty()).isEqualByComparingTo("6");

        // DO line stamped with the current MAC (100)
        mockMvc.perform(get("/api/v1/inventory/dos/" + do1Id).header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].unitCost").value(100.0));

        assertThat(ledgerRepository.findAll()).anyMatch(l -> l.getMovementType() == MovementType.OUT
                && l.getProductId().equals(productId)
                && l.getQtyDelta().compareTo(new BigDecimal("-4")) == 0
                && l.getUnitCost().compareTo(new BigDecimal("100")) == 0);

        String doNo = mockMvc.perform(get("/api/v1/inventory/dos/" + do1Id).header("Authorization", accountantAuth))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"doNo\":\"([^\"]+)\".*", "$1");
        JsonNode journal = findJournal(accountantAuth, doNo);
        assertThat(journal.path("sourceType").asText()).isEqualTo("DO");
        assertThat(hasLine(journal, "5010", "debit", "400")).isTrue();
        assertThat(hasLine(journal, "1200", "credit", "400")).isTrue();

        // second delivery of the remaining 6 units → SO DELIVERED
        MvcResult do2 = createDelivery(warehouseAuth, soId, soLineId, 6);
        UUID do2Id = UUID.fromString(objectMapper.readTree(do2.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/inventory/dos/" + do2Id + "/confirm")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/sales/orders/" + soId).header("Authorization", salesAuth))
                .andExpect(jsonPath("$.data.status").value("DELIVERED"));
        var finalBalance = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(finalBalance.getOnHandQty()).isEqualByComparingTo("10");
        assertThat(finalBalance.getReservedQty()).isEqualByComparingTo("0");
    }

    @Test
    void deliveringMoreThanRemainingQuantityIsRejected() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        UUID customerId = createCustomer();
        receiveStock(warehouseId, productId, "30", "100");

        JsonNode approvedSo = createApprovedSo(salesAuth, directorAuth, customerId, warehouseId, productId, 10);
        UUID soId = UUID.fromString(approvedSo.path("id").asText());
        String soLineId = approvedSo.path("lines").get(0).path("id").asText();

        // 11 units against a 10-unit approved sales order is rejected
        mockMvc.perform(post("/api/v1/inventory/dos")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "soId", soId,
                                "deliveryDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("soLineId", soLineId, "deliveredQty", 11))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    void salesInvoicePostingPostsArRevenueAndOutputVatAndIsImmutable() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        UUID customerId = createCustomer();

        MvcResult created = mockMvc.perform(post("/api/v1/sales/invoices")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "invoiceDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of(
                                        "description", "Dell Latitude 5440",
                                        "qty", 10, "unitPrice", 150, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.invoiceNo").value(org.hamcrest.Matchers.startsWith("INV-")))
                .andExpect(jsonPath("$.data.subtotal").value(1500.0))
                .andExpect(jsonPath("$.data.taxAmount").value(150.0))
                .andExpect(jsonPath("$.data.totalAmount").value(1650.0))
                .andReturn();
        UUID invoiceId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        // sales has no sales:invoice:post authority
        mockMvc.perform(post("/api/v1/sales/invoices/" + invoiceId + "/post")
                        .header("Authorization", salesAuth))
                .andExpect(status().isForbidden());

        MvcResult posted = mockMvc.perform(post("/api/v1/sales/invoices/" + invoiceId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"))
                .andExpect(jsonPath("$.data.journalEntryId").isNotEmpty())
                .andReturn();
        String journalId = objectMapper.readTree(posted.getResponse().getContentAsString())
                .path("data").path("journalEntryId").asText();

        MvcResult journalResult = mockMvc.perform(get("/api/v1/accounting/journal-entries/" + journalId)
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk()).andReturn();
        JsonNode journal = objectMapper.readTree(journalResult.getResponse().getContentAsString()).path("data");
        assertThat(journal.path("sourceType").asText()).isEqualTo("INVOICE");
        assertThat(hasLine(journal, "1100", "debit", "1650")).isTrue();
        assertThat(hasLine(journal, "4010", "credit", "1500")).isTrue();
        assertThat(hasLine(journal, "2110", "credit", "150")).isTrue();
        assertThat(journal.path("totalDebit").decimalValue())
                .isEqualByComparingTo(journal.path("totalCredit").decimalValue());

        // posted invoice is immutable
        mockMvc.perform(put("/api/v1/sales/invoices/" + invoiceId)
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "invoiceDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of("description", "Edit attempt", "qty", 1,
                                        "unitPrice", 1, "discountRate", 0, "taxRate", 0))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void salesReturnRestoresStockAtOriginalCostAndReversesCogs() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        UUID customerId = createCustomer();
        receiveStock(warehouseId, productId, "20", "100");

        JsonNode approvedSo = createApprovedSo(salesAuth, directorAuth, customerId, warehouseId, productId, 10);
        UUID soId = UUID.fromString(approvedSo.path("id").asText());
        String soLineId = approvedSo.path("lines").get(0).path("id").asText();

        MvcResult doCreated = createDelivery(warehouseAuth, soId, soLineId, 8);
        JsonNode doData = objectMapper.readTree(doCreated.getResponse().getContentAsString()).path("data");
        UUID doId = UUID.fromString(doData.path("id").asText());
        String doLineId = doData.path("lines").get(0).path("id").asText();
        mockMvc.perform(post("/api/v1/inventory/dos/" + doId + "/confirm")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk());

        var afterDelivery = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(afterDelivery.getOnHandQty()).isEqualByComparingTo("12");

        // return requires a reason
        mockMvc.perform(post("/api/v1/sales/returns")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "doId", doId,
                                "returnDate", LocalDate.now().toString(),
                                "reason", " ",
                                "lines", List.of(Map.of("doLineId", doLineId, "returnedQty", 2))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        MvcResult returnCreated = mockMvc.perform(post("/api/v1/sales/returns")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "doId", doId,
                                "returnDate", LocalDate.now().toString(),
                                "reason", "Damaged on arrival",
                                "lines", List.of(Map.of("doLineId", doLineId, "returnedQty", 2))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.returnNo").value(org.hamcrest.Matchers.startsWith("SRN-")))
                .andReturn();
        UUID returnId = UUID.fromString(objectMapper.readTree(returnCreated.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(post("/api/v1/sales/returns/" + returnId + "/receive")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/sales/returns/" + returnId + "/submit")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"));

        // warehouse keeper cannot approve a sales return
        mockMvc.perform(post("/api/v1/sales/returns/" + returnId + "/approve")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/sales/returns/" + returnId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        String returnNo = mockMvc.perform(get("/api/v1/sales/returns/" + returnId)
                        .header("Authorization", accountantAuth))
                .andReturn().getResponse().getContentAsString()
                .replaceAll(".*\"returnNo\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(post("/api/v1/sales/returns/" + returnId + "/receive")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"));

        var afterReturn = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(afterReturn.getOnHandQty()).isEqualByComparingTo("14");
        assertThat(afterReturn.getMovingAvgCost()).isEqualByComparingTo("100");

        assertThat(ledgerRepository.findAll()).anyMatch(l -> l.getMovementType() == MovementType.RETURN_IN
                && l.getProductId().equals(productId)
                && l.getQtyDelta().compareTo(new BigDecimal("2")) == 0
                && l.getUnitCost().compareTo(new BigDecimal("100")) == 0);

        // COGS reversal: DR 1200 / CR 5010 for 2 x 100 = 200
        JsonNode journal = findJournal(accountantAuth, returnNo);
        assertThat(journal.path("sourceType").asText()).isEqualTo("SALES_RETURN");
        assertThat(hasLine(journal, "1200", "debit", "200")).isTrue();
        assertThat(hasLine(journal, "5010", "credit", "200")).isTrue();
    }

    // ---------------------------------------------------------------- helpers

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private JsonNode findJournal(String auth, String search) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/accounting/journal-entries")
                        .param("search", search).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("items").get(0);
    }

    private boolean hasLine(JsonNode journal, String accountCode, String side, String amount) {
        for (JsonNode line : journal.path("lines")) {
            if (line.path("accountCode").asText().equals(accountCode)
                    && line.path(side).decimalValue().compareTo(new BigDecimal(amount)) == 0) {
                return true;
            }
        }
        return false;
    }

    private MvcResult createDelivery(String warehouseAuth, UUID soId, String soLineId, int qty) throws Exception {
        return mockMvc.perform(post("/api/v1/inventory/dos")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "soId", soId,
                                "deliveryDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("soLineId", soLineId, "deliveredQty", qty))))))
                .andExpect(status().isCreated()).andReturn();
    }

    private JsonNode createApprovedSo(String salesAuth, String directorAuth, UUID customerId,
                                      UUID warehouseId, UUID productId, int qty) throws Exception {
        MvcResult soCreated = mockMvc.perform(post("/api/v1/sales/orders")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("productId", productId, "orderedQty", qty,
                                        "unitPrice", 150, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        UUID soId = UUID.fromString(objectMapper.readTree(soCreated.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/sales/orders/" + soId + "/submit").header("Authorization", salesAuth))
                .andExpect(status().isOk());
        MvcResult approved = mockMvc.perform(post("/api/v1/sales/orders/" + soId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(approved.getResponse().getContentAsString()).path("data");
    }

    private void receiveStock(UUID warehouseId, UUID productId, String qty, String unitCost) {
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId, new BigDecimal(qty),
                new BigDecimal(unitCost), MovementType.IN, "TEST", null, "RCV", null, null));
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
                                "code", "WH-DO-" + suffix(),
                                "name", "Delivery Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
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
