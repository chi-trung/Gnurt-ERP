package com.gnurt.erp.modules.identity.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.identity.domain.Role;
import com.gnurt.erp.modules.identity.domain.User;
import com.gnurt.erp.modules.identity.domain.UserStatus;
import com.gnurt.erp.modules.identity.infrastructure.RoleRepository;
import com.gnurt.erp.modules.identity.infrastructure.UserRepository;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private static final String USER_PASSWORD = "Test@12345";

    @Test
    void loginReturnsAccessTokenRefreshTokenAndProfile() throws Exception {
        JsonNode data = ApiTestSupport.login(mockMvc, objectMapper,
                ApiTestSupport.ADMIN_EMAIL, ApiTestSupport.ADMIN_PASSWORD);

        assertThat(data.path("tokenType").asText()).isEqualTo("Bearer");
        assertThat(data.path("accessToken").asText()).isNotBlank();
        assertThat(data.path("refreshToken").asText()).isNotBlank();
        assertThat(data.path("expiresIn").asLong()).isPositive();
        assertThat(data.path("user").path("email").asText()).isEqualTo(ApiTestSupport.ADMIN_EMAIL);
        assertThat(data.path("user").path("roles").toString()).contains("ADMIN");
        assertThat(data.path("user").path("permissions").toString()).contains("identity:user:manage");
    }

    @Test
    void loginWithWrongPasswordReturns401Envelope() throws Exception {
        String body = objectMapper.writeValueAsString(
                Map.of("email", ApiTestSupport.ADMIN_EMAIL, "password", "wrong-password"));
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void meRequiresTokenAndReturnsCurrentProfile() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        String auth = ApiTestSupport.adminAuthorization(mockMvc, objectMapper);
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(ApiTestSupport.ADMIN_EMAIL))
                .andExpect(jsonPath("$.data.roles").isArray());
    }

    @Test
    void refreshRotatesTokenAndReuseRevokesFamily() throws Exception {
        String email = uniqueEmail("rotate");
        createUser(email, "SALES", UserStatus.ACTIVE);

        JsonNode first = ApiTestSupport.login(mockMvc, objectMapper, email, USER_PASSWORD);
        String firstRefresh = first.path("refreshToken").asText();

        MvcResult rotated = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", firstRefresh))))
                .andExpect(status().isOk())
                .andReturn();
        String secondRefresh = objectMapper.readTree(rotated.getResponse().getContentAsString())
                .path("data").path("refreshToken").asText();
        assertThat(secondRefresh).isNotBlank().isNotEqualTo(firstRefresh);

        // Replaying the rotated token is rejected and revokes the whole token family.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", firstRefresh))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", secondRefresh))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshToken() throws Exception {
        String email = uniqueEmail("logout");
        createUser(email, "SALES", UserStatus.ACTIVE);

        JsonNode tokens = ApiTestSupport.login(mockMvc, objectMapper, email, USER_PASSWORD);
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", ApiTestSupport.bearer(tokens))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", tokens.path("refreshToken").asText()))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("refreshToken", tokens.path("refreshToken").asText()))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void lockedUserCannotLoginReturns403() throws Exception {
        String email = uniqueEmail("locked");
        createUser(email, "SALES", UserStatus.LOCKED);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", USER_PASSWORD))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@gnurt-erp.local";
    }

    private void createUser(String email, String roleCode, UserStatus status) {
        Role role = roleRepository.findByCode(roleCode).orElseThrow();
        User user = new User(email, passwordEncoder.encode(USER_PASSWORD), "Integration Test User", null, null, null);
        user.replaceRoles(Set.of(role));
        user.changeStatus(status);
        userRepository.save(user);
    }
}
