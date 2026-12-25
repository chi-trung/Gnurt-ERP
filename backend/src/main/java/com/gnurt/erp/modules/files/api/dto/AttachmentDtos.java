package com.gnurt.erp.modules.files.api.dto;

import java.time.Instant;
import java.util.UUID;

public final class AttachmentDtos {

    private AttachmentDtos() {
    }

    public record AttachmentResponse(
            UUID id,
            String entityType,
            UUID entityId,
            String fileName,
            String contentType,
            long sizeBytes,
            String checksumSha256,
            UUID uploadedBy,
            Instant createdAt,
            String downloadUrl) {
    }

    public record AttachmentDownload(byte[] content, String fileName, String contentType) {
    }
}
