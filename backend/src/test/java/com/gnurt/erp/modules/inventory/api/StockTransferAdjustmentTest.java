package com.gnurt.erp.modules.inventory.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.api.event.StockAdjustmentApprovedEvent;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.inventory.infrastructure.StockBalanceRepository;
import com.gnurt.erp.modules.inventory.infrastructure.StockLedgerRepository;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(StockTransferAdjustmentTest.EventCaptureConfig.class)
class StockTransferAdjustmentTest extends PostgresTestSupport {

    static final List<StockAdjustmentApprovedEvent> CAPTURED = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class EventCaptureConfig {
        @Bean
        CaptureListener stockAdjustmentEventCapture() {
            return new CaptureListener();
        }
    }

    static class CaptureListener {
        @org.springframework.context.event.EventListener
        public void onAdjustmentApproved(StockAdjustmentApprovedEvent event) {
            CAPTURED.add(event);
        }
    }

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

    @BeforeEach
    void clearEvents() {
        CAPTURED.clear();
    }

    @Test
    void transferMovesStockAtSourceMacAndKeepsTotalInventoryValue() throws Exception {
        String adminAuth = adminAuth();
        UUID warehouseA = createWarehouse();
        UUID warehouseB = createWarehouse();
        UUID productId = createProduct();

        inventoryFacade.receive(new InventoryMovementCommand(warehouseA, productId,
                new BigDecimal("10"), new BigDecimal("100"), MovementType.IN, "TEST", null, "RCV-1", null, null));

        // WH-B already holds 10 units at 140 so the destination MAC must be recalculated
        inventoryFacade.receive(new InventoryMovementCommand(warehouseB, productId,
                new BigDecimal("10"), new BigDecimal("140"), MovementType.IN, "TEST", null, "RCV-2", null, null));

        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        MvcResult created = mockMvc.perform(post("/api/v1/inventory/transfers")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fromWarehouseId", warehouseA,
                                "toWarehouseId", warehouseB,
                                "transferDate", LocalDate.now().toString(),
                                "notes", "Rebalance stock",
                                "lines", List.of(Map.of("productId", productId, "qty", 4))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.transferNo").value(org.hamcrest.Matchers.startsWith("TRF-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        JsonNode createdData = objectMapper.readTree(created.getResponse().getContentAsString()).path("data");
        UUID transferId = UUID.fromString(createdData.path("id").asText());

        mockMvc.perform(post("/api/v1/inventory/transfers/" + transferId + "/complete")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        var source = balanceRepository.findByWarehouseIdAndProductId(warehouseA, productId).orElseThrow();
        var destination = balanceRepository.findByWarehouseIdAndProductId(warehouseB, productId).orElseThrow();

        assertThat(source.getOnHandQty()).isEqualByComparingTo("6");
        assertThat(source.getMovingAvgCost()).isEqualByComparingTo("100");
        assertThat(destination.getOnHandQty()).isEqualByComparingTo("14");
        // (10*140 + 4*100) / 14 = 128.5714
        assertThat(destination.getMovingAvgCost()).isEqualByComparingTo("128.5714");

        // Total company inventory value unchanged: 6*100 + 14*128.5714 = 2400 = 10*100 + 10*140
        BigDecimal sourceValue = source.getOnHandQty().multiply(source.getMovingAvgCost());
        BigDecimal destinationValue = destination.getOnHandQty().multiply(destination.getMovingAvgCost());
        BigDecimal totalBefore = new BigDecimal("10").multiply(new BigDecimal("100"))
                .add(new BigDecimal("10").multiply(new BigDecimal("140")));
        assertThat(sourceValue.add(destinationValue).subtract(totalBefore).abs())
                .isLessThanOrEqualTo(new BigDecimal("0.01"));

        var ledger = ledgerRepository.findAll().stream()
                .filter(l -> l.getReferenceNo() != null && l.getReferenceNo().startsWith("TRF-"))
                .toList();
        assertThat(ledger).hasSize(2);
        assertThat(ledger).anyMatch(l -> l.getMovementType() == MovementType.TRANSFER_OUT
                && l.getWarehouseId().equals(warehouseA)
                && l.getQtyDelta().compareTo(new BigDecimal("-4")) == 0
                && l.getUnitCost().compareTo(new BigDecimal("100")) == 0);
        assertThat(ledger).anyMatch(l -> l.getMovementType() == MovementType.TRANSFER_IN
                && l.getWarehouseId().equals(warehouseB)
                && l.getQtyDelta().compareTo(new BigDecimal("4")) == 0
                && l.getUnitCost().compareTo(new BigDecimal("100")) == 0);

        // completing twice is an illegal transition
        mockMvc.perform(post("/api/v1/inventory/transfers/" + transferId + "/complete")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        mockMvc.perform(get("/api/v1/inventory/transfers/" + transferId)
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fromWarehouseCode").isNotEmpty())
                .andExpect(jsonPath("$.data.toWarehouseCode").isNotEmpty());
    }

    @Test
    void transferWithInsufficientStockFailsAndMovesNothing() throws Exception {
        UUID warehouseA = createWarehouse();
        UUID warehouseB = createWarehouse();
        UUID productId = createProduct();
        inventoryFacade.receive(new InventoryMovementCommand(warehouseA, productId,
                new BigDecimal("2"), new BigDecimal("50"), MovementType.IN, "TEST", null, "RCV-1", null, null));

        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        MvcResult created = mockMvc.perform(post("/api/v1/inventory/transfers")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fromWarehouseId", warehouseA,
                                "toWarehouseId", warehouseB,
                                "transferDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("productId", productId, "qty", 5))))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID transferId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        long ledgerBefore = ledgerRepository.count();
        mockMvc.perform(post("/api/v1/inventory/transfers/" + transferId + "/complete")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_STOCK"));

        assertThat(ledgerRepository.count()).isEqualTo(ledgerBefore);
        mockMvc.perform(get("/api/v1/inventory/transfers/" + transferId)
                        .header("Authorization", warehouseAuth))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
        assertThat(balanceRepository.findByWarehouseIdAndProductId(warehouseA, productId).orElseThrow()
                .getOnHandQty()).isEqualByComparingTo("2");
    }

    @Test
    void adjustmentRequiresReasonAndPostsShortageGlInstructionOnApproval() throws Exception {
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId,
                new BigDecimal("10"), new BigDecimal("100"), MovementType.IN, "TEST", null, "RCV-1", null, null));

        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");

        // missing reason -> 400 VALIDATION_ERROR
        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "adjustmentDate", LocalDate.now().toString(),
                                "reason", "  ",
                                "lines", List.of(Map.of("productId", productId, "countedQty", 7))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[?(@.field=='reason')]").exists());

        MvcResult created = mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "adjustmentDate", LocalDate.now().toString(),
                                "reason", "Quarterly stock count - 12/2026",
                                "lines", List.of(Map.of("productId", productId, "countedQty", 7))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.adjustmentNo").value(org.hamcrest.Matchers.startsWith("ADJ-")))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        UUID adjustmentId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        // submit snapshots system qty and variance
        mockMvc.perform(post("/api/v1/inventory/adjustments/" + adjustmentId + "/submit")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.data.lines[0].systemQty").value(10.0))
                .andExpect(jsonPath("$.data.lines[0].varianceQty").value(-3.0));

        // warehouse keeper cannot approve
        mockMvc.perform(post("/api/v1/inventory/adjustments/" + adjustmentId + "/approve")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        mockMvc.perform(post("/api/v1/inventory/adjustments/" + adjustmentId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approvedBy").isNotEmpty());

        assertThat(balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow()
                .getOnHandQty()).isEqualByComparingTo("7");

        // Shortage 3 x 100 = 300: DR 5020 / CR 1200
        assertThat(CAPTURED).hasSize(1);
        List<StockAdjustmentApprovedEvent.JournalInstruction> instructions = CAPTURED.get(0).instructions();
        assertThat(instructions).anyMatch(i -> i.accountCode().equals("5020")
                && i.debit().compareTo(new BigDecimal("300")) == 0 && i.credit().signum() == 0);
        assertThat(instructions).anyMatch(i -> i.accountCode().equals("1200")
                && i.credit().compareTo(new BigDecimal("300")) == 0 && i.debit().signum() == 0);

        // Approving again is an illegal transition
        mockMvc.perform(post("/api/v1/inventory/adjustments/" + adjustmentId + "/approve")
                        .header("Authorization", directorAuth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void adjustmentSurplusPostsGainInstructionAndRejectRequiresReason() throws Exception {
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId,
                new BigDecimal("10"), new BigDecimal("80"), MovementType.IN, "TEST", null, "RCV-1", null, null));

        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");

        MvcResult created = mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "adjustmentDate", LocalDate.now().toString(),
                                "reason", "Found extra units during count",
                                "lines", List.of(Map.of("productId", productId, "countedQty", 12))))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID adjustmentId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(post("/api/v1/inventory/adjustments/" + adjustmentId + "/submit")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/inventory/adjustments/" + adjustmentId + "/approve")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        assertThat(balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow()
                .getOnHandQty()).isEqualByComparingTo("12");
        // Surplus 2 x 80 = 160: DR 1200 / CR 5030
        assertThat(CAPTURED).hasSize(1);
        assertThat(CAPTURED.get(0).instructions()).anyMatch(i -> i.accountCode().equals("1200")
                && i.debit().compareTo(new BigDecimal("160")) == 0);
        assertThat(CAPTURED.get(0).instructions()).anyMatch(i -> i.accountCode().equals("5030")
                && i.credit().compareTo(new BigDecimal("160")) == 0);

        // Second adjustment: reject requires a non-empty reason
        MvcResult second = mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "adjustmentDate", LocalDate.now().toString(),
                                "reason", "Recount",
                                "lines", List.of(Map.of("productId", productId, "countedQty", 12))))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID secondId = UUID.fromString(objectMapper.readTree(second.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/inventory/adjustments/" + secondId + "/submit")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/inventory/adjustments/" + secondId + "/reject")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", " "))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/inventory/adjustments/" + secondId + "/reject")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Count not verified"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));
    }

    // ---------------------------------------------------------------- helpers

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }

    private UUID createWarehouse() throws Exception {
        String auth = adminAuth();
        MvcResult branches = mockMvc.perform(get("/api/v1/masterdata/branches").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        String branchId = objectMapper.readTree(branches.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();
        String code = "WH-TRF-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/warehouses")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "branchId", branchId, "code", code, "name", "Transfer Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createProduct() throws Exception {
        String auth = adminAuth();
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        MvcResult category = mockMvc.perform(post("/api/v1/masterdata/categories")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CAT-" + suffix, "name", "IT Accessories"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "U" + suffix, "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-" + suffix,
                                "name", "Logitech MX Keys",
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
