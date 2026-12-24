package com.gnurt.erp.shared.web;

import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ApiEnvelopeIntegrationTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void actuatorHealthIsPublicAndReportsUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void openApiDocumentationIsPubliclyReachable() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("gnurt-erp API"));
    }

    @Test
    void protectedEndpointWithoutCredentialsReturnsUnauthorizedEnvelope() throws Exception {
        mockMvc.perform(get("/api/v1/test-support/ok"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.traceId").exists());
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void successResponseUsesStandardEnvelope() throws Exception {
        mockMvc.perform(get("/api/v1/test-support/ok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("pong"))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.traceId").exists());
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void domainExceptionMapsToPinnedHttpStatusAndErrorCode() throws Exception {
        mockMvc.perform(get("/api/v1/test-support/domain-error"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.error.message")
                        .value("Available stock for SKU-LAP-001 in WH-HCM is 3, requested 5."))
                .andExpect(jsonPath("$.error.details[0].field").value("lines[0].qty"))
                .andExpect(jsonPath("$.error.details[0].message").value("Exceeds available stock (3)"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void validationFailureReturnsFieldDetails() throws Exception {
        mockMvc.perform(post("/api/v1/test-support/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"\",\"qty\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details").isArray())
                .andExpect(jsonPath("$.error.details[?(@.field=='sku')]").exists())
                .andExpect(jsonPath("$.error.details[?(@.field=='qty')]").exists());
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void unexpectedExceptionNeverLeaksInternals() throws Exception {
        String body = mockMvc.perform(get("/api/v1/test-support/unexpected-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("boom");
        assertThat(body).doesNotContain("IllegalStateException");
    }
}
