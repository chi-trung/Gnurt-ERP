package com.gnurt.erp.modules.inventory.api;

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
 * Issue #105 - serial number tracking & warranty lookup.
 */
@SpringBootTest
@AutoConfigureMockMvc
class StockSerialTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registerDispatchAndWarrantyLookup() throws Exception {
        String adminAuth = adminAuth();
        String warehouseAuth = bearer("warehouse@gnurt-erp.local");
        String salesAuth = bearer("sales@gnurt-erp.local");
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID warehouseId = createWarehouse(adminAuth);
        UUID customerId = createCustomer(adminAuth);
        String suffix = suffix();
        List<String> serials = List.of("SN-" + suffix + "-001", "SN-" + suffix + "-002", "SN-" + suffix + "-003");

        MvcResult registered = mockMvc.perform(post("/api/v1/inventory/serials/register")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productId", productId,
                                "warehouseId", warehouseId,
                                "receivedDate", LocalDate.now().toString(),
                                "notes", "Received from supplier",
                                "serialNumbers", serials))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.registeredCount").value(3))
                .andExpect(jsonPath("$.data.serials.length()").value(3))
                .andExpect(jsonPath("$.data.serials[0].status").value("IN_STOCK"))
                .andReturn();
        JsonNode result = objectMapper.readTree(registered.getResponse().getContentAsString()).path("data");
        assertThat(result.path("serials").get(0).path("sku").asText()).isNotBlank();
        assertThat(result.path("serials").get(0).path("warehouseCode").asText()).isNotBlank();

        // duplicate serial numbers are rejected with 409
        mockMvc.perform(post("/api/v1/inventory/serials/register")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productId", productId,
                                "warehouseId", warehouseId,
                                "serialNumbers", List.of(serials.get(0))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        // list with search
        mockMvc.perform(get("/api/v1/inventory/serials")
                        .param("search", "SN-" + suffix)
                        .param("status", "IN_STOCK")
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3));

        // warranty before dispatch: no end date yet
        mockMvc.perform(get("/api/v1/inventory/serials/warranty/" + serials.get(0))
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_STOCK"))
                .andExpect(jsonPath("$.data.warrantyMonths").value(12))
                .andExpect(jsonPath("$.data.underWarranty").value(false));

        // dispatch 2 of 3 serials to a customer
        LocalDate delivered = LocalDate.now();
        MvcResult dispatched = mockMvc.perform(post("/api/v1/inventory/serials/dispatch")
                        .header("Authorization", warehouseAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "deliveredDate", delivered.toString(),
                                "serialNumbers", List.of(serials.get(0), serials.get(1))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].status").value("DELIVERED"))
                .andExpect(jsonPath("$.data[0].customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.data[0].warrantyEndDate").value(delivered.plusMonths(12).toString()))
                .andReturn();
        assertThat(objectMapper.readTree(dispatched.getResponse().getContentAsString())
                .path("data").get(0).path("deliveredDate").asText()).isEqualTo(delivered.toString());

        // warranty lookup after dispatch: covered with ~365 days remaining
        mockMvc.perform(get("/api/v1/inventory/serials/warranty/" + serials.get(0))
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"))
                .andExpect(jsonPath("$.data.underWarranty").value(true))
                .andExpect(jsonPath("$.data.customerName").isNotEmpty())
                .andExpect(jsonPath("$.data.daysRemaining").value(org.hamcrest.Matchers.greaterThan(300)));

        // unknown serial + RBAC
        mockMvc.perform(get("/api/v1/inventory/serials/warranty/UNKNOWN-" + suffix)
                        .header("Authorization", warehouseAuth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
        mockMvc.perform(post("/api/v1/inventory/serials/register")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productId", productId, "warehouseId", warehouseId,
                                "serialNumbers", List.of("SN-X-" + suffix)))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/inventory/serials/dispatch")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "serialNumbers", List.of(serials.get(2))))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/inventory/serials"))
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
                                "code", "WH-SN-" + suffix(),
                                "name", "Serial Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createCustomer(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CUS-SN-" + suffix(),
                                "name", "Serial Customer " + suffix(),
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
                                "code", "CAT-SN-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "USN-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-SN-" + suffix(),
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
