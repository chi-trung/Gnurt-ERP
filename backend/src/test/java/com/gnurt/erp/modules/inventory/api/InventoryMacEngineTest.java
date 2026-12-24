package com.gnurt.erp.modules.inventory.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.StockMovementResult;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.inventory.infrastructure.StockBalanceRepository;
import com.gnurt.erp.modules.inventory.infrastructure.StockLedgerRepository;
import com.gnurt.erp.shared.exception.AppException;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class InventoryMacEngineTest extends PostgresTestSupport {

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
    void movingAverageCostWorkedExampleFromBusinessFlows() {
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();

        receive(warehouseId, productId, "10", "100");
        receive(warehouseId, productId, "10", "140");

        var balanceAfterReceipts = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(balanceAfterReceipts.getOnHandQty()).isEqualByComparingTo("20");
        assertThat(balanceAfterReceipts.getMovingAvgCost()).isEqualByComparingTo("120");

        StockMovementResult issue = inventoryFacade.issue(command(warehouseId, productId, "15", MovementType.OUT));

        // Unit cost stamped on the OUT movement is the current MAC; MAC itself never changes on OUT
        assertThat(issue.unitCost()).isEqualByComparingTo("120");
        assertThat(issue.totalCost()).isEqualByComparingTo("1800");
        assertThat(issue.balanceAfter()).isEqualByComparingTo("5");
        assertThat(issue.avgCostAfter()).isEqualByComparingTo("120");

        var balance = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(balance.getOnHandQty()).isEqualByComparingTo("5");
        assertThat(balance.getMovingAvgCost()).isEqualByComparingTo("120");

        var ledger = ledgerRepository.findAll().stream()
                .filter(entry -> entry.getWarehouseId().equals(warehouseId)
                        && entry.getProductId().equals(productId))
                .toList();
        assertThat(ledger).hasSize(3);
        assertThat(ledger).anyMatch(l -> l.getMovementType() == MovementType.OUT
                && l.getUnitCost().compareTo(new BigDecimal("120")) == 0
                && l.getQtyDelta().compareTo(new BigDecimal("-15")) == 0
                && l.getBalanceAfter().compareTo(new BigDecimal("5")) == 0);
    }

    @Test
    void issuingMoreThanAvailableThrowsInsufficientStockAndRollsBack() {
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        receive(warehouseId, productId, "5", "100");

        long ledgerCountBefore = ledgerRepository.count();

        assertThatThrownBy(() -> inventoryFacade.issue(command(warehouseId, productId, "8", MovementType.OUT)))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).errorCode().name()).isEqualTo("INSUFFICIENT_STOCK"));

        var balance = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(balance.getOnHandQty()).isEqualByComparingTo("5");
        assertThat(ledgerRepository.count()).isEqualTo(ledgerCountBefore);
    }

    @Test
    void reservationLifecycleNeverAllowsNegativeAvailableStock() {
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        receive(warehouseId, productId, "10", "50");

        inventoryFacade.reserve(warehouseId, productId, new BigDecimal("4"));
        var balance = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(balance.getReservedQty()).isEqualByComparingTo("4");
        assertThat(balance.availableQty()).isEqualByComparingTo("6");

        assertThatThrownBy(() -> inventoryFacade.reserve(warehouseId, productId, new BigDecimal("7")))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).errorCode().name()).isEqualTo("INSUFFICIENT_STOCK"));

        StockMovementResult issue = inventoryFacade.issueReserved(
                command(warehouseId, productId, "4", MovementType.OUT));
        assertThat(issue.balanceAfter()).isEqualByComparingTo("6");
        var after = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(after.getReservedQty()).isEqualByComparingTo("0");
        assertThat(after.getOnHandQty()).isEqualByComparingTo("6");

        inventoryFacade.reserve(warehouseId, productId, new BigDecimal("2"));
        inventoryFacade.releaseReservation(warehouseId, productId, new BigDecimal("2"));
        assertThat(balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow()
                .getReservedQty()).isEqualByComparingTo("0");
    }

    @Test
    void concurrentIssuesPreventNegativeStock() throws Exception {
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        receive(warehouseId, productId, "5", "100");

        int threads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Boolean> outcomes = Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    gate.await(10, TimeUnit.SECONDS);
                    inventoryFacade.issue(command(warehouseId, productId, "4", MovementType.OUT));
                    outcomes.add(true);
                } catch (Exception ex) {
                    outcomes.add(false);
                }
            });
        }
        gate.countDown();
        executor.shutdown();
        assertThat(executor.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

        assertThat(outcomes).containsExactlyInAnyOrder(true, false);
        var balance = balanceRepository.findByWarehouseIdAndProductId(warehouseId, productId).orElseThrow();
        assertThat(balance.getOnHandQty()).isEqualByComparingTo("1");
    }

    @Test
    void balancesAndLedgerApisHideCostForSalesAndShowItForAccountant() throws Exception {
        UUID warehouseId = createWarehouse();
        UUID productId = createProduct();
        String sku = mockMvc.perform(get("/api/v1/masterdata/products/" + productId)
                        .header("Authorization", ApiTestSupport.adminAuthorization(mockMvc, objectMapper)))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"sku\":\"([^\"]+)\".*", "$1");
        receive(warehouseId, productId, "10", "100");

        String salesAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "sales@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
        String accountantAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "accountant@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));

        String salesBalances = mockMvc.perform(get("/api/v1/inventory/balances")
                        .param("warehouseId", warehouseId.toString())
                        .param("search", sku)
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].sku").value(sku))
                .andExpect(jsonPath("$.data.items[0].availableQty").value(10.0))
                .andReturn().getResponse().getContentAsString();
        assertThat(salesBalances).doesNotContain("movingAvgCost");

        mockMvc.perform(get("/api/v1/inventory/balances")
                        .param("warehouseId", warehouseId.toString())
                        .param("search", sku)
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].movingAvgCost").value(100.0))
                .andExpect(jsonPath("$.data.items[0].warehouseCode").isNotEmpty())
                .andExpect(jsonPath("$.data.items[0].uomCode").isNotEmpty());

        String salesLedger = mockMvc.perform(get("/api/v1/inventory/ledger")
                        .param("warehouseId", warehouseId.toString())
                        .param("productId", productId.toString())
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].movementType").value("IN"))
                .andReturn().getResponse().getContentAsString();
        assertThat(salesLedger).doesNotContain("unitCost").doesNotContain("avgCostAfter");

        mockMvc.perform(get("/api/v1/inventory/ledger")
                        .param("productId", productId.toString())
                        .param("movementType", "IN")
                        .header("Authorization", accountantAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].unitCost").value(100.0))
                .andExpect(jsonPath("$.data.items[0].avgCostAfter").value(100.0));

        // warehouse role can read stock but ledgers require inventory:stock:read (present on WAREHOUSE)
        String warehouseAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "warehouse@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
        mockMvc.perform(get("/api/v1/inventory/ledger").header("Authorization", warehouseAuth))
                .andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- helpers

    private void receive(UUID warehouseId, UUID productId, String qty, String unitCost) {
        inventoryFacade.receive(new InventoryMovementCommand(warehouseId, productId,
                new BigDecimal(qty), new BigDecimal(unitCost), MovementType.IN,
                "TEST", null, "TEST-RCV", null, null));
    }

    private InventoryMovementCommand command(UUID warehouseId, UUID productId, String qty, MovementType type) {
        return new InventoryMovementCommand(warehouseId, productId, new BigDecimal(qty), null, type,
                "TEST", null, "TEST-MOV", null, null);
    }

    private String adminAuth() throws Exception {
        return ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
    }

    private UUID createWarehouse() {
        try {
            String auth = adminAuth();
            MvcResult branches = mockMvc.perform(get("/api/v1/masterdata/branches").header("Authorization", auth))
                    .andExpect(status().isOk()).andReturn();
            String branchId = objectMapper.readTree(branches.getResponse().getContentAsString())
                    .path("data").get(0).path("id").asText();
            String code = "WH-INV-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            MvcResult created = mockMvc.perform(post("/api/v1/masterdata/warehouses")
                            .header("Authorization", auth)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "branchId", branchId, "code", code, "name", "Inventory Test Warehouse"))))
                    .andExpect(status().isCreated()).andReturn();
            return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                    .path("data").path("id").asText());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private UUID createProduct() {
        try {
            String auth = adminAuth();
            String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            MvcResult category = mockMvc.perform(post("/api/v1/masterdata/categories")
                            .header("Authorization", auth)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "code", "CAT-" + suffix, "name", "Laptops & Computers"))))
                    .andExpect(status().isCreated()).andReturn();
            String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                    .path("data").path("id").asText();
            MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                            .header("Authorization", auth)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "code", "P" + suffix, "name", "Piece"))))
                    .andExpect(status().isCreated()).andReturn();
            String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                    .path("data").path("id").asText();
            MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                            .header("Authorization", auth)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "sku", "SKU-" + suffix,
                                    "name", "Dell Latitude 5440",
                                    "categoryId", categoryId,
                                    "uomId", uomId,
                                    "standardCost", 100,
                                    "salePrice", 150,
                                    "minStockLevel", 2))))
                    .andExpect(status().isCreated()).andReturn();
            return UUID.fromString(objectMapper.readTree(product.getResponse().getContentAsString())
                    .path("data").path("id").asText());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
