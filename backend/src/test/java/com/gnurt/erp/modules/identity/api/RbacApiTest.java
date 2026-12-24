package com.gnurt.erp.modules.identity.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.identity.application.seed.IdentitySeedData;
import com.gnurt.erp.modules.identity.application.seed.IdentitySeeder;
import com.gnurt.erp.modules.identity.infrastructure.PermissionRepository;
import com.gnurt.erp.modules.identity.infrastructure.RoleRepository;
import com.gnurt.erp.modules.identity.infrastructure.UserRepository;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RbacApiTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private IdentitySeeder identitySeeder;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PermissionRepository permissionRepository;

    @Autowired
    private UserRepository userRepository;

    private static final String USER_PASSWORD = "Test@12345";

    @Test
    void seededRolesAndPermissionMatrixMatchDomainOverview() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);

        JsonNode roles = objectMapper.readTree(mockMvc.perform(get("/api/v1/identity/roles")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");

        Map<String, JsonNode> byCode = new java.util.HashMap<>();
        roles.forEach(role -> {
            if (role.path("isSystem").asBoolean()) {
                byCode.put(role.path("code").asText(), role);
            }
        });

        assertThat(byCode.keySet()).containsExactlyInAnyOrder(
                "ADMIN", "DIRECTOR", "PURCHASING", "WAREHOUSE", "SALES", "ACCOUNTANT", "HR");
        assertThat(byCode.get("ADMIN").path("permissionCodes")).hasSize(IdentitySeedData.PERMISSIONS.size());
        assertThat(byCode.get("ADMIN").path("isSystem").asBoolean()).isTrue();

        Set<String> directorPermissions = codes(byCode.get("DIRECTOR").path("permissionCodes"));
        assertThat(directorPermissions).contains("sales:order:approve", "identity:audit:read");
        assertThat(directorPermissions).doesNotContain("identity:user:manage", "purchasing:po:write");

        Set<String> salesPermissions = codes(byCode.get("SALES").path("permissionCodes"));
        assertThat(salesPermissions).contains("sales:order:write", "sales:quotation:write");
        assertThat(salesPermissions).doesNotContain("inventory:cost:read", "sales:order:approve");

        JsonNode permissions = objectMapper.readTree(mockMvc.perform(get("/api/v1/identity/permissions")
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");
        assertThat(permissions).hasSize(IdentitySeedData.PERMISSIONS.size());
    }

    @Test
    void salesUserIsForbiddenFromUserAndRoleManagement() throws Exception {
        JsonNode salesTokens = ApiTestSupport.login(mockMvc, objectMapper, "sales@gnurt-erp.local",
                ApiTestSupport.DEMO_PASSWORD);
        String salesAuth = ApiTestSupport.bearer(salesTokens);

        mockMvc.perform(get("/api/v1/identity/users").header("Authorization", salesAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/identity/roles").header("Authorization", salesAuth))
                .andExpect(status().isForbidden());
    }

    @Test
    void permissionWithoutSalesOrderApproveReturns403() throws Exception {
        String salesAuth = ApiTestSupport.bearer(
                ApiTestSupport.login(mockMvc, objectMapper, "sales@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));
        String directorAuth = ApiTestSupport.bearer(
                ApiTestSupport.login(mockMvc, objectMapper, "director@gnurt-erp.local", ApiTestSupport.DEMO_PASSWORD));

        mockMvc.perform(post("/api/v1/test-support/approve-order").header("Authorization", salesAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        mockMvc.perform(post("/api/v1/test-support/approve-order").header("Authorization", directorAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("approved"));
    }

    @Test
    void createAndUpdateUserFlow() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String email = "rbac-" + UUID.randomUUID().toString().substring(0, 8) + "@gnurt-erp.local";

        MvcResult created = mockMvc.perform(post("/api/v1/identity/users")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", USER_PASSWORD,
                                "fullName", "New Accountant",
                                "roleCodes", List.of("ACCOUNTANT")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.roles[0]").value("ACCOUNTANT"))
                .andReturn();
        assertThat(created.getResponse().getContentAsString()).doesNotContain("password");

        UUID userId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(put("/api/v1/identity/users/" + userId)
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Promoted User",
                                "roleCodes", List.of("DIRECTOR")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Promoted User"))
                .andExpect(jsonPath("$.data.roles[0]").value("DIRECTOR"));

        mockMvc.perform(get("/api/v1/identity/users").param("search", email)
                        .header("Authorization", adminAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].fullName").value("Promoted User"));
    }

    @Test
    void duplicateEmailReturns409AndUnknownRoleReturns400() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);

        mockMvc.perform(post("/api/v1/identity/users")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "sales@gnurt-erp.local",
                                "password", USER_PASSWORD,
                                "fullName", "Duplicate",
                                "roleCodes", List.of("SALES")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        mockMvc.perform(post("/api/v1/identity/users")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "unknown-role-" + UUID.randomUUID().toString().substring(0, 6) + "@gnurt-erp.local",
                                "password", USER_PASSWORD,
                                "fullName", "Bad Role",
                                "roleCodes", List.of("NOT_A_ROLE")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("roleCodes"));
    }

    @Test
    void customRoleLifecycleAndPermissionReplacement() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String code = "AUDITOR_" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();

        MvcResult created = mockMvc.perform(post("/api/v1/identity/roles")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "Auditor",
                                "description", "Read-only auditor"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.isSystem").value(false))
                .andReturn();
        UUID roleId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        mockMvc.perform(put("/api/v1/identity/roles/" + roleId + "/permissions")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "permissionCodes", List.of("identity:audit:read", "accounting:journal:read")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissionCodes.length()").value(2));

        mockMvc.perform(put("/api/v1/identity/roles/" + roleId + "/permissions")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "permissionCodes", List.of("not:a:permission")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("permissionCodes"));
    }

    @Test
    void lockingUserImmediatelyRevokesActiveRefreshTokens() throws Exception {
        String adminAuth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        String email = "lock-revoke-" + UUID.randomUUID().toString().substring(0, 8) + "@gnurt-erp.local";

        MvcResult created = mockMvc.perform(post("/api/v1/identity/users")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", USER_PASSWORD,
                                "fullName", "Lock Test User",
                                "roleCodes", List.of("SALES")))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID userId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        JsonNode tokens = ApiTestSupport.login(mockMvc, objectMapper, email, USER_PASSWORD);
        String refreshToken = tokens.path("refreshToken").asText();

        mockMvc.perform(patch("/api/v1/identity/users/" + userId + "/status")
                        .header("Authorization", adminAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "LOCKED"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void seederIsIdempotent() {
        long rolesBefore = roleRepository.count();
        long permissionsBefore = permissionRepository.count();
        long usersBefore = userRepository.count();

        identitySeeder.seed();
        identitySeeder.seed();

        assertThat(roleRepository.count()).isEqualTo(rolesBefore);
        assertThat(permissionRepository.count()).isEqualTo(permissionsBefore);
        assertThat(userRepository.count()).isEqualTo(usersBefore);
        assertThat(roleRepository.findByCode("ADMIN").orElseThrow().isSystem()).isTrue();
    }

    private Set<String> codes(JsonNode array) {
        Set<String> result = new java.util.HashSet<>();
        array.forEach(node -> result.add(node.asText()));
        return result;
    }
}
