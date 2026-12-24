package com.gnurt.erp.modules.identity.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.identity.infrastructure.AuditLogRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuditLogTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ApplicationEventPublisher publisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void userMutationEmitsAuditRowQueryableViaApi() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String email = "audit-" + UUID.randomUUID().toString().substring(0, 8) + "@gnurt-erp.local";

        MvcResult created = mockMvc.perform(post("/api/v1/identity/users")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "Test@12345",
                                "fullName", "Audited User",
                                "roleCodes", List.of("SALES")))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID userId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        MvcResult search = mockMvc.perform(get("/api/v1/identity/audit-logs")
                        .param("entityType", "USER")
                        .param("entityId", userId.toString())
                        .param("action", "USER_CREATE")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].action").value("USER_CREATE"))
                .andExpect(jsonPath("$.data.items[0].actorEmail").value(ApiTestSupport.ADMIN_EMAIL))
                .andExpect(jsonPath("$.data.items[0].entityNo").value(email))
                .andReturn();

        String body = search.getResponse().getContentAsString();
        assertThat(body).doesNotContain("Test@12345");
    }

    @Test
    void auditLogsRequireAuditReadAuthority() throws Exception {
        String salesAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "sales@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));

        mockMvc.perform(get("/api/v1/identity/audit-logs").header("Authorization", salesAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        String accountantAuth = ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper,
                "accountant@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
        mockMvc.perform(get("/api/v1/identity/audit-logs").header("Authorization", accountantAuth))
                .andExpect(status().isOk());
    }

    @Test
    void auditLogResourceExposesNoMutationEndpoints() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        UUID anyId = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/identity/audit-logs/" + anyId).header("Authorization", adminAuth))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void sensitiveFieldsAreRedactedInSnapshots() throws Exception {
        UUID entityId = UUID.randomUUID();
        String action = "SENSITIVE_TEST_" + UUID.randomUUID().toString().substring(0, 6);

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", "ACTIVE");
        before.put("password", "Test@12345");
        before.put("passwordHash", "$2a$10$hashvalue");
        before.put("refreshToken", "opaque-refresh-value");
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("accessToken", "jwt-value");
        nested.put("safe", "kept");
        before.put("session", nested);

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> publisher.publishEvent(
                new AuditLogEvent(null, null, action, "USER", entityId, "audit@gnurt-erp.local",
                        before, Map.of("status", "LOCKED"), null)));

        MvcResult result = mockMvc.perform(get("/api/v1/identity/audit-logs")
                        .param("action", action)
                        .param("entityId", entityId.toString())
                        .header("Authorization", ApiTestSupport.adminAuthorization(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn();

        String json = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("beforeJson").asText();
        assertThat(json).contains("[REDACTED]");
        assertThat(json).contains("\"safe\":\"kept\"");
        assertThat(json).doesNotContain("hashvalue");
        assertThat(json).doesNotContain("opaque-refresh-value");
        assertThat(json).doesNotContain("jwt-value");
    }

    @Test
    void rolledBackTransactionLeavesNoAuditRow() {
        UUID entityId = UUID.randomUUID();
        String action = "ROLLBACK_TEST_" + UUID.randomUUID().toString().substring(0, 6);

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            publisher.publishEvent(AuditLogEvent.of(action, "USER", entityId, "rollback@gnurt-erp.local",
                    null, Map.of("status", "ACTIVE")));
            status.setRollbackOnly();
        });

        assertThat(auditLogRepository.findAll())
                .noneMatch(log -> action.equals(log.getAction()));
    }

    @Test
    void queryFiltersByActorAndDateRangeNewestFirst() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        JsonNode me = objectMapper.readTree(mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", adminAuth))
                .andReturn().getResponse().getContentAsString()).path("data");
        String adminId = me.path("id").asText();

        MvcResult result = mockMvc.perform(get("/api/v1/identity/audit-logs")
                        .param("actorId", adminId)
                        .param("fromDate", LocalDate.now().minusDays(1).toString())
                        .param("toDate", LocalDate.now().plusDays(1).toString())
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode items = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("items");
        assertThat(items.size()).isGreaterThan(0);
        for (int i = 0; i < items.size(); i++) {
            assertThat(items.get(i).path("actorId").asText()).isEqualTo(adminId);
            if (i > 0) {
                assertThat(items.get(i - 1).path("createdAt").asText())
                        .isGreaterThanOrEqualTo(items.get(i).path("createdAt").asText());
            }
        }
    }
}
