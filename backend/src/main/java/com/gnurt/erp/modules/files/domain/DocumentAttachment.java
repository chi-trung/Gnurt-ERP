package com.gnurt.erp.modules.files.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Metadata row for a file stored in object storage and linked to a business document through a
 * generic (entity_type, entity_id) reference (V15__init_attachments.sql, issue #34).
 */
@Entity
@Table(name = "document_attachments")
public class DocumentAttachment extends AuditableEntity {

    @Column(name = "entity_type", nullable = false, length = 32)
    private String entityType;

    @Column(name = "entity_id", nullable = false)
    private UUID entityId;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 128)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "storage_bucket", nullable = false, length = 64)
    private String storageBucket;

    @Column(name = "storage_key", nullable = false, length = 512)
    private String storageKey;

    @Column(name = "checksum_sha256", nullable = false, length = 64)
    private String checksumSha256;

    @Column(name = "uploaded_by")
    private UUID uploadedBy;

    protected DocumentAttachment() {
        // JPA
    }

    public DocumentAttachment(String entityType, UUID entityId, String fileName, String contentType,
                              long sizeBytes, String storageBucket, String storageKey,
                              String checksumSha256, UUID uploadedBy) {
        this.entityType = entityType;
        this.entityId = entityId;
        this.fileName = fileName;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.storageBucket = storageBucket;
        this.storageKey = storageKey;
        this.checksumSha256 = checksumSha256;
        this.uploadedBy = uploadedBy;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getStorageBucket() {
        return storageBucket;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getChecksumSha256() {
        return checksumSha256;
    }

    public UUID getUploadedBy() {
        return uploadedBy;
    }
}
