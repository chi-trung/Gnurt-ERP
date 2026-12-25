package com.gnurt.erp.modules.files.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.testsupport.ApiTestSupport;
import com.gnurt.erp.testsupport.PostgresTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.storage.max-file-size-bytes=4096",
        "app.storage.local-dir=${java.io.tmpdir}/gnurt-erp-files-test"
})
@AutoConfigureMockMvc
class FileAttachmentTest extends PostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void uploadsToObjectStorageThenDownloadsTheSameBytes() throws Exception {
        String auth = bearer("purchasing@gnurt-erp.local");
        UUID poId = UUID.randomUUID();
        byte[] content = "%PDF-1.4 supplier invoice content".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "supplier-invoice-001.pdf",
                "application/pdf", content);

        MvcResult uploaded = mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(file)
                        .param("entityType", "PO")
                        .param("entityId", poId.toString())
                        .header("Authorization", auth))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.entityType").value("PO"))
                .andExpect(jsonPath("$.data.entityId").value(poId.toString()))
                .andExpect(jsonPath("$.data.fileName").value("supplier-invoice-001.pdf"))
                .andExpect(jsonPath("$.data.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.data.sizeBytes").value(content.length))
                .andExpect(jsonPath("$.data.checksumSha256").isNotEmpty())
                .andExpect(jsonPath("$.data.downloadUrl").isNotEmpty())
                .andReturn();

        JsonNode data = objectMapper.readTree(uploaded.getResponse().getContentAsString()).path("data");
        String attachmentId = data.path("id").asText();

        MvcResult download = mockMvc.perform(get("/api/v1/files/" + attachmentId + "/download")
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("X-Content-Type-Options", "nosniff"))
                .andReturn();
        assertThat(download.getResponse().getContentAsByteArray()).isEqualTo(content);

        // list filtered by the PO shows the attachment
        mockMvc.perform(get("/api/v1/files")
                        .param("entityType", "PO")
                        .param("entityId", poId.toString())
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(attachmentId));
    }

    @Test
    void rejectsDisallowedExtensionsAndOversizedFiles() throws Exception {
        String auth = bearer("sales@gnurt-erp.local");
        UUID entityId = UUID.randomUUID();

        MockMultipartFile executable = new MockMultipartFile("file", "malware.exe",
                "application/octet-stream", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(executable)
                        .param("entityType", "SO")
                        .param("entityId", entityId.toString())
                        .header("Authorization", auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("file"));

        MockMultipartFile tooBig = new MockMultipartFile("file", "big.pdf", "application/pdf", new byte[5000]);
        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(tooBig)
                        .param("entityType", "SO")
                        .param("entityId", entityId.toString())
                        .header("Authorization", auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details[0].field").value("file"));

        // unsupported entity type
        MockMultipartFile valid = new MockMultipartFile("file", "receipt.png", "image/png", new byte[]{9, 9});
        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(valid)
                        .param("entityType", "SPACESHIP")
                        .param("entityId", entityId.toString())
                        .header("Authorization", auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    void unknownAttachmentIsNotFoundAndAuthenticationIsRequired() throws Exception {
        String auth = bearer("accountant@gnurt-erp.local");
        mockMvc.perform(get("/api/v1/files/" + UUID.randomUUID() + "/download")
                        .header("Authorization", auth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));

        MockMultipartFile file = new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[]{1});
        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(file)
                        .param("entityType", "PO")
                        .param("entityId", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/files"))
                .andExpect(status().isUnauthorized());
    }

    private String bearer(String email) throws Exception {
        return ApiTestSupport.bearer(ApiTestSupport.login(mockMvc, objectMapper, email, ApiTestSupport.DEMO_PASSWORD));
    }
}
