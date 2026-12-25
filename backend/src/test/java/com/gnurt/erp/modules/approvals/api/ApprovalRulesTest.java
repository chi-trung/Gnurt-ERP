package com.gnurt.erp.modules.approvals.api;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #108 - configurable multi-level approval rules engine.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApprovalRulesTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void defaultRulesExistAndRuleCrudIsAdminOnly() throws Exception {
        String adminAuth = adminAuth();
        String directorAuth = bearer("director@gnurt-erp.local");

        MvcResult list = mockMvc.perform(get("/api/v1/approvals/rules").header("Authorization", adminAuth))
                .andExpect(status().isOk()).andReturn();
        JsonNode rules = objectMapper.readTree(list.getResponse().getContentAsString()).path("data");
        assertThat(rules.size()).isGreaterThanOrEqualTo(5);
        java.util.Set<String> codes = new java.util.HashSet<>();
        rules.forEach(rule -> codes.add(rule.path("code").asText()));
        assertThat(codes).contains("PO_LOW", "PO_MID", "PO_HIGH", "SO_STD", "PR_STD");

        mockMvc.perform(get("/api/v1/approvals/rules").header("Authorization", directorAuth))
                .andExpect(status().isForbidden());

        String code = "TEST_RULE_" + suffix();
        Map<String, Object> payload = Map.of(
                "code", code,
                "name", "Test two-step rule",
                "docType", "STOCK_ADJUSTMENT",
                "minAmount", 0,
                "isActive", true,
                "priority", 50,
                "steps", List.of(
                        Map.of("stepOrder", 2, "requiredRoleCode", "accountant", "stepLabel", "Second check"),
                        Map.of("stepOrder", 1, "requiredRoleCode", "director", "stepLabel", "First check")));
        MvcResult created = mockMvc.perform(post("/api/v1/approvals/rules")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.docType").value("STOCK_ADJUSTMENT"))
                .andExpect(jsonPath("$.data.steps.length()").value(2))
                .andExpect(jsonPath("$.data.steps[0].stepOrder").value(1))
                .andExpect(jsonPath("$.data.steps[0].requiredRoleCode").value("DIRECTOR"))
                .andReturn();
        String ruleId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // duplicate code
        mockMvc.perform(post("/api/v1/approvals/rules")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        // invalid docType
        mockMvc.perform(post("/api/v1/approvals/rules")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "BAD_" + suffix(), "name", "Bad", "docType", "SPACESHIP",
                                "minAmount", 0, "steps", List.of(Map.of("stepOrder", 1,
                                        "requiredRoleCode", "DIRECTOR", "stepLabel", "x"))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        // update replaces steps
        mockMvc.perform(put("/api/v1/approvals/rules/" + ruleId)
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code, "name", "Updated rule", "docType", "STOCK_ADJUSTMENT",
                                "minAmount", 0, "maxAmount", 1000000, "isActive", true, "priority", 5,
                                "steps", List.of(Map.of("stepOrder", 1,
                                        "requiredRoleCode", "DIRECTOR", "stepLabel", "Only step"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Updated rule"))
                .andExpect(jsonPath("$.data.steps.length()").value(1));

        mockMvc.perform(get("/api/v1/approvals/instances")).andExpect(status().isUnauthorized());
    }

    @Test
    void singleStepPrApprovalFlow() throws Exception {
        String adminAuth = adminAuth();
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String salesAuth = bearer("sales@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID prId = createPr(purchasingAuth, adminAuth, productId);

        MvcResult instances = mockMvc.perform(get("/api/v1/approvals/instances")
                        .param("docType", "PR")
                        .param("docId", prId.toString())
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk()).andReturn();
        JsonNode list = objectMapper.readTree(instances.getResponse().getContentAsString()).path("data");
        assertThat(list.size()).isEqualTo(1);
        JsonNode instance = list.get(0);
        assertThat(instance.path("status").asText()).isEqualTo("PENDING");
        assertThat(instance.path("ruleName").asText()).contains("requisition");
        assertThat(instance.path("totalSteps").asInt()).isEqualTo(1);
        assertThat(instance.path("steps").get(0).path("status").asText()).isEqualTo("PENDING");
        assertThat(instance.path("steps").get(0).path("requiredRoleCode").asText()).isEqualTo("PURCHASING");
        String instanceId = instance.path("id").asText();

        // sales role does not hold ROLE_PURCHASING
        mockMvc.perform(post("/api/v1/approvals/instances/" + instanceId + "/act")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("action", "APPROVE"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        mockMvc.perform(post("/api/v1/approvals/instances/" + instanceId + "/act")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("action", "APPROVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.steps[0].status").value("APPROVED"))
                .andExpect(jsonPath("$.data.steps[0].actedBy").isNotEmpty());
    }

    @Test
    void multiLevelPoRuleWalksDirectorThenAccountantAndRejectRequiresReason() throws Exception {
        String adminAuth = adminAuth();
        String purchasingAuth = bearer("purchasing@gnurt-erp.local");
        String directorAuth = bearer("director@gnurt-erp.local");
        String accountantAuth = bearer("accountant@gnurt-erp.local");
        String salesAuth = bearer("sales@gnurt-erp.local");

        UUID productId = createProduct(adminAuth);
        UUID supplierId = createSupplier(adminAuth);
        UUID warehouseId = createWarehouse(adminAuth);

        // high-value PO (60 x 2,000,000 = 120,000,000 + VAT) -> PO_HIGH (DIRECTOR then ACCOUNTANT)
        UUID poId = createSubmittedPo(purchasingAuth, supplierId, warehouseId, productId, 60, 2000000);
        JsonNode instance = findInstance(purchasingAuth, "PO", poId);
        assertThat(instance.path("totalSteps").asInt()).isEqualTo(2);
        assertThat(instance.path("steps").get(0).path("requiredRoleCode").asText()).isEqualTo("DIRECTOR");
        assertThat(instance.path("steps").get(0).path("status").asText()).isEqualTo("PENDING");
        assertThat(instance.path("steps").get(1).path("requiredRoleCode").asText()).isEqualTo("ACCOUNTANT");
        assertThat(instance.path("steps").get(1).path("status").asText()).isEqualTo("WAITING");
        String instanceId = instance.path("id").asText();

        mockMvc.perform(post("/api/v1/approvals/instances/" + instanceId + "/act")
                        .header("Authorization", salesAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("action", "APPROVE"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/approvals/instances/" + instanceId + "/act")
                        .header("Authorization", directorAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("action", "APPROVE", "reason", "Budget approved"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.currentStep").value(2))
                .andExpect(jsonPath("$.data.steps[1].status").value("PENDING"));

        mockMvc.perform(post("/api/v1/approvals/instances/" + instanceId + "/act")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("action", "APPROVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // acting on a completed instance is rejected
        mockMvc.perform(post("/api/v1/approvals/instances/" + instanceId + "/act")
                        .header("Authorization", accountantAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("action", "APPROVE"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"));

        // mid-value PO (30 x 1,000,000 = 30,000,000) -> PO_MID (DIRECTOR only) and reject requires a reason
        UUID po2Id = createSubmittedPo(purchasingAuth, supplierId, warehouseId, productId, 30, 1000000);
        JsonNode instance2 = findInstance(purchasingAuth, "PO", po2Id);
        assertThat(instance2.path("totalSteps").asInt()).isEqualTo(1);
        String instance2Id = instance2.path("id").asText();

        mockMvc.perform(post("/api/v1/approvals/instances/" + instance2Id + "/act")
                        .header("Authorization", directorAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("action", "REJECT"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("reason"));

        mockMvc.perform(post("/api/v1/approvals/instances/" + instance2Id + "/act")
                        .header("Authorization", directorAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("action", "REJECT", "reason", "Too expensive"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.steps[0].reason").value("Too expensive"));
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode findInstance(String auth, String docType, UUID docId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/approvals/instances")
                        .param("docType", docType)
                        .param("docId", docId.toString())
                        .header("Authorization", auth))
                .andExpect(status().isOk()).andReturn();
        JsonNode list = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
        assertThat(list.size()).isGreaterThanOrEqualTo(1);
        return list.get(0);
    }

    private UUID createPr(String purchasingAuth, String adminAuth, UUID productId) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/purchasing/requisitions")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestDate", LocalDate.now().toString(),
                                "lines", List.of(Map.of("productId", productId, "qty", 5,
                                        "estimatedPrice", 100))))))
                .andExpect(status().isCreated()).andReturn();
        UUID prId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/purchasing/requisitions/" + prId + "/submit")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk());
        return prId;
    }

    private UUID createSubmittedPo(String purchasingAuth, UUID supplierId, UUID warehouseId,
                                   UUID productId, int qty, int unitPrice) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/purchasing/orders")
                        .header("Authorization", purchasingAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "supplierId", supplierId,
                                "warehouseId", warehouseId,
                                "orderDate", LocalDate.now().toString(),
                                "expectedDate", LocalDate.now().plusDays(7).toString(),
                                "lines", List.of(Map.of("productId", productId, "orderedQty", qty,
                                        "unitPrice", unitPrice, "discountRate", 0, "taxRate", 10))))))
                .andExpect(status().isCreated()).andReturn();
        UUID poId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
        mockMvc.perform(post("/api/v1/purchasing/orders/" + poId + "/submit")
                        .header("Authorization", purchasingAuth))
                .andExpect(status().isOk());
        return poId;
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
                                "code", "WH-APR-" + suffix(),
                                "name", "Approval Test Warehouse"))))
                .andExpect(status().isCreated()).andReturn();
        return UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
    }

    private UUID createSupplier(String auth) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/masterdata/suppliers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "SUP-APR-" + suffix(),
                                "name", "Dell Technologies Vietnam",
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
                                "code", "CAT-APR-" + suffix(), "name", "Laptops & Computers"))))
                .andExpect(status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(category.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult uom = mockMvc.perform(post("/api/v1/masterdata/uoms")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "UAPR-" + suffix(), "name", "Piece"))))
                .andExpect(status().isCreated()).andReturn();
        String uomId = objectMapper.readTree(uom.getResponse().getContentAsString())
                .path("data").path("id").asText();
        MvcResult product = mockMvc.perform(post("/api/v1/masterdata/products")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "SKU-APR-" + suffix(),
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
