package com.gnurt.erp.modules.sales.api;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #103 - B2B price lists, volume discount resolution and overlap guard.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PriceListTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void priceListResolutionAndOverlapGuard() throws Exception {
        String adminAuth = adminAuth();
        String salesAuth = bearer("sales@gnurt-erp.local");
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID customerId = createCustomer(adminAuth);
        String code = "PL-RETAIL-" + suffix();

        MvcResult created = mockMvc.perform(post("/api/v1/sales/price-lists")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "Retail volume tier",
                                "tier", "RETAIL",
                                "currency", "VND",
                                "effectiveFrom", LocalDate.now().minusDays(1).toString(),
                                "isActive", true,
                                "rules", List.of(
                                        Map.of("productId", productId, "minQty", 1,
                                                "unitPrice", 180, "discountRate", 0),
                                        Map.of("productId", productId, "minQty", 10,
                                                "unitPrice", 160, "discountRate", 5))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.tier").value("RETAIL"))
                .andExpect(jsonPath("$.data.ruleCount").value(2))
                .andReturn();
        String priceListId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // qty 5 -> the minQty 1 break applies
        mockMvc.perform(get("/api/v1/sales/price-lists/resolve")
                        .param("customerId", customerId.toString())
                        .param("productId", productId.toString())
                        .param("qty", "5")
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(true))
                .andExpect(jsonPath("$.data.priceListCode").value(code))
                .andExpect(jsonPath("$.data.tier").value("RETAIL"))
                .andExpect(jsonPath("$.data.unitPrice").value(180.0))
                .andExpect(jsonPath("$.data.minQty").value(1.0))
                .andExpect(jsonPath("$.data.finalUnitPrice").value(180.0));

        // qty 12 -> the minQty 10 break applies plus the 5% discount
        mockMvc.perform(get("/api/v1/sales/price-lists/resolve")
                        .param("customerId", customerId.toString())
                        .param("productId", productId.toString())
                        .param("qty", "12")
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(true))
                .andExpect(jsonPath("$.data.unitPrice").value(160.0))
                .andExpect(jsonPath("$.data.discountRate").value(5.0))
                .andExpect(jsonPath("$.data.minQty").value(10.0))
                .andExpect(jsonPath("$.data.finalUnitPrice").value(152.0));

        // before the effective window -> fallback to the product sale price
        mockMvc.perform(get("/api/v1/sales/price-lists/resolve")
                        .param("customerId", customerId.toString())
                        .param("productId", productId.toString())
                        .param("qty", "5")
                        .param("asOfDate", LocalDate.now().minusDays(10).toString())
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(false))
                .andExpect(jsonPath("$.data.unitPrice").value(200.0))
                .andExpect(jsonPath("$.data.finalUnitPrice").value(200.0));

        // overlap guard: another active RETAIL list for the same product/break overlaps
        mockMvc.perform(post("/api/v1/sales/price-lists")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "PL-DUP-" + suffix(),
                                "name", "Overlapping list",
                                "tier", "RETAIL",
                                "effectiveFrom", LocalDate.now().toString(),
                                "isActive", true,
                                "rules", List.of(Map.of("productId", productId, "minQty", 1,
                                        "unitPrice", 175))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        // duplicate product/minQty within the same request
        mockMvc.perform(post("/api/v1/sales/price-lists")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "PL-DUP2-" + suffix(),
                                "name", "Duplicate break",
                                "tier", "RETAIL",
                                "effectiveFrom", LocalDate.now().plusYears(1).toString(),
                                "isActive", true,
                                "rules", List.of(
                                        Map.of("productId", productId, "minQty", 1, "unitPrice", 100),
                                        Map.of("productId", productId, "minQty", 1, "unitPrice", 90))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        // a different tier may price the same product/break
        mockMvc.perform(post("/api/v1/sales/price-lists")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "PL-WHOLE-" + suffix(),
                                "name", "Wholesale tier",
                                "tier", "WHOLESALE",
                                "effectiveFrom", LocalDate.now().toString(),
                                "isActive", true,
                                "rules", List.of(Map.of("productId", productId, "minQty", 1,
                                        "unitPrice", 170))))))
                .andExpect(status().isCreated());

        // update replaces rules
        mockMvc.perform(put("/api/v1/sales/price-lists/" + priceListId)
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "Retail volume tier v2",
                                "tier", "RETAIL",
                                "effectiveFrom", LocalDate.now().minusDays(1).toString(),
                                "isActive", true,
                                "rules", List.of(Map.of("productId", productId, "minQty", 1,
                                        "unitPrice", 185))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Retail volume tier v2"))
                .andExpect(jsonPath("$.data.ruleCount").value(1));

        // list + RBAC
        mockMvc.perform(get("/api/v1/sales/price-lists")
                        .param("search", code)
                        .header("Authorization", salesAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));
        mockMvc.perform(get("/api/v1/sales/price-lists")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/sales/price-lists"))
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

    private UUID createCustomer(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/customers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CUS-PL-" + suffix(),
                                "name", "Price List Customer",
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
                                "code", "CAT-PL-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "UPL-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-PL-" + suffix(),
                                "name", "Dell Latitude 5440",
                                "categoryId", categoryId,
                                "uomId", uomId,
                                "standardCost", 100,
                                "salePrice", 200,
                                "minStockLevel", 2))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(product.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }
}
