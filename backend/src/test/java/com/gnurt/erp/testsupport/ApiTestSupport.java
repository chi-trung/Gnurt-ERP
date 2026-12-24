package com.gnurt.erp.testsupport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Small helper for authenticating test requests against the real /api/v1/auth endpoints.
 */
public final class ApiTestSupport {

    public static final String ADMIN_EMAIL = "admin@gnurt-erp.local";
    public static final String ADMIN_PASSWORD = "Admin@123456";
    public static final String DEMO_PASSWORD = "Erp@123456";

    private ApiTestSupport() {
    }

    public static JsonNode login(MockMvc mockMvc, ObjectMapper objectMapper, String email, String password)
            throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("email", email, "password", password));
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    public static String bearer(JsonNode authData) {
        return "Bearer " + authData.path("accessToken").asText();
    }

    public static String adminAuthorization(MockMvc mockMvc, ObjectMapper objectMapper) throws Exception {
        return bearer(login(mockMvc, objectMapper, ADMIN_EMAIL, ADMIN_PASSWORD));
    }
}
