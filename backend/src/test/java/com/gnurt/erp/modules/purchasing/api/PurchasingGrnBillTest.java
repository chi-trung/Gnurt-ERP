package com.gnurt.erp.modules.purchasing.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class PurchasingGrnBillTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private StockBalanceRepository balanceRepository;

    @Autowired
    private StockLedgerRepository ledgerRepository;

    @Test
    void partialReceiptsUpdatePoStatusStockAndPostGrniEntry() throws Exception {
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        UUID productId = createProduct();
        UUID supplierId = createSupplier();
        UUID warehouseId = createWarehouse();
        JsonNode po = createApprovedPo(purchasingAuth, directorAuth, supplierId, warehouseId, productId, 100, 100);
        UUID poId = UUID.fromString(po.path("id").asText());
        String poLineId = po.path("lines").get(0).path("id").asText();

        // GRN #1 receives 60 of 100
        UUID grn1 = createGrn(warehouseAuth, poId, poLineId, 60);
        mockMvc.perform(post("/api/v1/inventory/grns/" + grn1 + "/confirm")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(get("/api/v1/purchasing/orders/" + poId).header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_RECEIVED"))
                .andExpect(jsonPath("$.data.lines[0].receivedQty").value(60.0));

        var balance = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(balance.getOnHandQty()).isEqualByComparingTo("60");
        assertThat(balance.getMovingAvgCost()).isEqualByComparingTo("100");

        String grnNo1 = mockMvc.perform(get("/api/v1/inventory/grns/" + grn1).header("Authorization", warehouseAuth))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"grnNo\":\"([^\"]+)\".*", "$1");
        assertThat(ledgerRepository.findAll()).anyMatch(l -> l.getMovementType().name().equals("IN")
                && l.getProductId().equals(productId)
                && l.getQtyDelta().compareTo(new BigDecimal("60")) == 0);

        // GRN confirm posts DR 1200 / CR 2020 for 60 x 100 = 6000
        MvcResult journalResult = mockMvc.perform(get("/api/v1/accounting/journal-entries")
                        .param("search", grnNo1)
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].sourceType").value("GRN"))
                .andReturn();
        JsonNode journal = objectMapper.readTree(journalResult.getResponse().getContentAsString())
                .path("data").path("items").get(0);
        assertThat(journal.path("totalDebit").decimalValue()).isEqualByComparingTo("6000");
        assertThat(journal.path("totalCredit").decimalValue()).isEqualByComparingTo("6000");
        boolean debitInventory = false;
        boolean creditGrni = false;
        for (JsonNode line : journal.path("lines")) {
            String code = line.path("accountCode").asText();
            if (code.equals("1200") && line.path("debit").decimalValue().compareTo(new BigDecimal("6000")) == 0) {
                debitInventory = true;
            }
            if (code.equals("2020") && line.path("credit").decimalValue().compareTo(new BigDecimal("6000")) == 0) {
                creditGrni = true;
            }
        }
        assertThat(debitInventory).isTrue();
        assertThat(creditGrni).isTrue();

        // GRN #2 receives the remaining 40 -> PO becomes RECEIVED
        UUID grn2 = createGrn(warehouseAuth, poId, poLineId, 40);
        mockMvc.perform(post("/api/v1/inventory/grns/" + grn2 + "/confirm")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/purchasing/orders/" + poId).header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.lines[0].receivedQty").value(100.0));
        assertThat(balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow()
                .getOnHandQty()).isEqualByComparingTo("100");
    }

    @Test
    void overReceivingIsRejectedAtCreateAndConfirmTime() throws Exception {
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");

        UUID productId = createProduct();
        UUID supplierId = createSupplier();
        UUID warehouseId = createWarehouse();
        JsonNode po = createApprovedPo(purchasingAuth, directorAuth, supplierId, warehouseId, productId, 100, 100);
        UUID poId = UUID.fromString(po.path("id").asText());
        String poLineId = po.path("lines").get(0).path("id").asText();

        // 110 against a 100-unit PO is rejected immediately
        mockMvc.perform(post("/api/v1/inventory/grns")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "poId", poId,
                                "receiptDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("poLineId", poLineId, "receivedQty", 110))))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("OVER_RECEIVING_NOT_ALLOWED"));

        UUID firstGrn = createGrn(warehouseAuth, poId, poLineId, 70);
        UUID secondGrn = createGrn(warehouseAuth, poId, poLineId, 40);

        mockMvc.perform(post("/api/v1/inventory/grns/" + firstGrn + "/confirm")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk());

        // remaining is now 30, so confirming the 40-unit GRN must fail atomically
        mockMvc.perform(post("/api/v1/inventory/grns/" + secondGrn + "/confirm")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("OVER_RECEIVING_NOT_ALLOWED"));

        assertThat(balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow()
                .getOnHandQty()).isEqualByComparingTo("70");
    }

    @Test
    void supplierBillPostingPostsGrniVatAndApEntry() throws Exception {
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");

        UUID supplierId = createSupplier();
        MvcResult created = mockMvc.perform(post("/api/v1/purchasing/bills")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierInvoiceRef", "DELL-INV-8891",
                                "supplierId", supplierId,
                                "billDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of(
                                        "description", "Dell Latitude 5440",
                                        "qty", 100, "unitPrice", 100, "taxRate", 10))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.billNo").value(org.hamcrest.Matchers.startsWith("BILL-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.subtotal").value(10000.0))
                .andExpect(jsonPath("$.data.taxAmount").value(1000.0))
                .andExpect(jsonPath("$.data.totalAmount").value(11000.0))
                .andReturn();
        UUID billId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        // warehouse keeper cannot post bills
        mockMvc.perform(post("/api/v1/purchasing/bills/" + billId + "/post")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isForbidden());

        MvcResult posted = mockMvc.perform(post("/api/v1/purchasing/bills/" + billId + "/post")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("POSTED"))
                .andExpect(jsonPath("$.data.journalEntryId").isNotEmpty())
                .andReturn();
        String journalEntryId = objectMapper.readTree(posted.getResponse().getContentAsString())
                .path("data").path("journalEntryId").asText();

        MvcResult journalResult = mockMvc.perform(get("/api/v1/accounting/journal-entries/" + journalEntryId)
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceType").value("BILL"))
                .andReturn();
        JsonNode journal = objectMapper.readTree(journalResult.getResponse().getContentAsString()).path("data");
        assertThat(journal.path("totalDebit").decimalValue()).isEqualByComparingTo("11000");
        assertThat(journal.path("totalCredit").decimalValue()).isEqualByComparingTo("11000");

        boolean debitGrni = false;
        boolean debitVat = false;
        boolean creditAp = false;
        for (JsonNode line : journal.path("lines")) {
            String code = line.path("accountCode").asText();
            BigDecimal debit = line.path("debit").decimalValue();
            BigDecimal credit = line.path("credit").decimalValue();
            if (code.equals("2020") && debit.compareTo(new BigDecimal("10000")) == 0) {
                debitGrni = true;
            }
            if (code.equals("1310") && debit.compareTo(new BigDecimal("1000")) == 0) {
                debitVat = true;
            }
            if (code.equals("2010") && credit.compareTo(new BigDecimal("11000")) == 0) {
                creditAp = true;
            }
        }
        assertThat(debitGrni).isTrue();
        assertThat(debitVat).isTrue();
        assertThat(creditAp).isTrue();

        // posted bills are immutable
        mockMvc.perform(put("/api/v1/purchasing/bills/" + billId)
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "billDate", LocalDate.now().toString(),
                                "dueDate", LocalDate.now().plusDays(30).toString(),
                                "lines", List.of(Map.of(
                                        "description", "Edit attempt",
                                        "qty", 1, "unitPrice", 1, "taxRate", 0))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void grnAndBillEndpointsRespectRbac() throws Exception {
        String salesAuth = bearer("sales@gnurt-erp.local");
        // sales may view stock (inventory:stock:read) but cannot confirm receipts or see supplier bills
        mockMvc.perform(post("/api/v1/inventory/grns/" + UUID.randomUUID() + "/confirm")
                        .header("Authorization", salesAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/v1/purchasing/bills").header("Authorization", salesAuth))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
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
                                        "unitPrice", unitPrice, "discountRate", 0, "taxRate", 0))))))
                .andExpect(status().isCreated()).andReturn();
        UUID poId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/submit")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk());
        MvcResult approved = mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(approved.getResponse().getContentAsString()).path("data");
    }

    private UUID createGrn(String warehouseAuth, UUID poId, String poLineId, int qty) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/inventory/grns")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "poId", poId,
                                "receiptDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("poLineId", poLineId, "receivedQty", qty))))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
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
                                "code", "WH-GRN-" + suffix(),
                                "name", "GRN Test Warehouse"))))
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
