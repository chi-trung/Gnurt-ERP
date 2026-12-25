package com.gnurt.erp.modules.notifications.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #109 - notification center, SLA scan and SSE stream.
 */
@SpringBootTest
@AutoConfigureMockMvc
class NotificationTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void submitEventsSlaScanReadAndSseStream() throws Exception {
        String adminAuth = adminAuth();
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID supplierId = createSupplier(adminAuth);
        UUID warehouseId = createWarehouse(adminAuth);

        // submitting a PR emits a notification to the PURCHASING role (audit-event listener)
        MvcResult prCreated = mockMvc.perform(post("/api/v1/purchasing/requisitions")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("productId", productId, "qty", 4,
                                        "estimatedPrice", 100))))))
                .andExpect(status().isCreated()).andReturn();
        String prId = objectMapper.readTree(prCreated.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/purchasing/requisitions/" + prId + "/submit")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk());

        MvcResult purchasingNotifications = mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk())
                .andReturn();
        boolean sawPrSubmitted = false;
        for (JsonNode notification : objectMapper.readTree(
                purchasingNotifications.getResponse().getContentAsString()).path("data")) {
            if ("PR".equals(notification.path("entityType").asText())
                    && notification.path("title").asText().contains("submitted")) {
                sawPrSubmitted = true;
            }
        }
        assertThat(sawPrSubmitted).isTrue();

        // a PO pending approval for more than 24h triggers an SLA warning for DIRECTOR
        MvcResult poCreated = mockMvc.perform(post("/api/v1/purchasing/orders")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("productId", productId, "orderedQty", 5,
                                        "unitPrice", 100, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        String poId = objectMapper.readTree(poCreated.getResponse().getContentAsString())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/submit")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk());
        jdbcTemplate.update("update purchase_orders set updated_at = now() - interval '2 days' where id = ?",
                UUID.fromString(poId));

        mockMvc.perform(post("/api/v1/notifications/scan-sla")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        // idempotent: a second scan creates nothing new for the same document
        mockMvc.perform(post("/api/v1/notifications/scan-sla")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(0));

        MvcResult directorNotifications = mockMvc.perform(get("/api/v1/notifications")
                        .param("unreadOnly", "true")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andReturn();
        String slaNotificationId = null;
        for (JsonNode notification : objectMapper.readTree(
                directorNotifications.getResponse().getContentAsString()).path("data")) {
            if ("WARNING".equals(notification.path("severity").asText())
                    && "PO".equals(notification.path("entityType").asText())
                    && poId.equals(notification.path("entityId").asText())) {
                assertThat(notification.path("isRead").asBoolean()).isFalse();
                slaNotificationId = notification.path("id").asText();
            }
        }
        assertThat(slaNotificationId).isNotNull();

        // mark one notification read
        mockMvc.perform(post("/api/v1/notifications/" + slaNotificationId + "/read")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true))
                .andExpect(jsonPath("$.data.readAt").isNotEmpty());

        // create a second SLA notification then read-all
        jdbcTemplate.update("update purchase_orders set updated_at = now() - interval '3 days' where id = ?",
                UUID.fromString(poId));
        jdbcTemplate.update("""
                delete from notifications where entity_type = 'PO' and entity_id = ? and severity = 'WARNING'
                """, UUID.fromString(poId));
        mockMvc.perform(post("/api/v1/notifications/scan-sla").header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        mockMvc.perform(post("/api/v1/notifications/read-all").header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        mockMvc.perform(get("/api/v1/notifications")
                        .param("unreadOnly", "true")
                        .header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        // SSE stream starts an async text/event-stream response
        mockMvc.perform(get("/api/v1/notifications/stream")
                        .header("Authorization", directorAuth))
                .andExpect(request().asyncStarted());

        // unauthenticated requests are rejected
        mockMvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/notifications/stream")).andExpect(status().isUnauthorized());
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
                                "code", "WH-NT-" + suffix(),
                                "name", "Notification Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createSupplier(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "SUP-NT-" + suffix(),
                                "name", "Notification Test Supplier",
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
                                "code", "CAT-NT-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "UNT-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-NT-" + suffix(),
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
