package com.gnurt.erp.modules.files.application;

import com.gnurt.erp.modules.files.api.dto.AttachmentDtos.AttachmentDownload;
import com.gnurt.erp.modules.files.api.dto.AttachmentDtos.AttachmentResponse;
import com.gnurt.erp.modules.files.domain.AttachmentEntityType;
import com.gnurt.erp.modules.files.domain.DocumentAttachment;
import com.gnurt.erp.modules.files.infrastructure.DocumentAttachmentRepository;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.storage.FileStorage;
import com.gnurt.erp.shared.storage.FileStorage.StoredObject;
import com.gnurt.erp.shared.storage.StorageProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Uploads, lists and streams document attachments (issue #34). Bytes go to object storage
 * (MinIO in production), metadata to document_attachments.
 */
@Service
public class FileAttachmentService {

    /** Extension -> canonical content type; the served Content-Type never trusts the client. */
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "pdf", "application/pdf",
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "xls", "application/vnd.ms-excel",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    private static final UUID NIL_UUID = new UUID(0L, 0L);

    private final DocumentAttachmentRepository repository;
    private final FileStorage fileStorage;
    private final StorageProperties properties;

    public FileAttachmentService(DocumentAttachmentRepository repository, FileStorage fileStorage,
                                 StorageProperties properties) {
        this.repository = repository;
        this.fileStorage = fileStorage;
        this.properties = properties;
    }

    @Transactional
    public AttachmentResponse upload(MultipartFile file, String entityTypeRaw, String entityIdRaw, UUID uploaderId) {
        List<AppException.FieldIssue> issues = new ArrayList<>();

        String originalName = file == null ? null : file.getOriginalFilename();
        String fileName = sanitizeFileName(originalName);
        String extension = extensionOf(fileName);

        if (file == null || file.isEmpty()) {
            issues.add(new AppException.FieldIssue("file", "A file is required"));
        } else {
            if (!ALLOWED_TYPES.containsKey(extension)) {
                issues.add(new AppException.FieldIssue("file",
                        "File type '." + extension + "' is not allowed"));
            }
            if (file.getSize() > properties.getMaxFileSizeBytes()) {
                issues.add(new AppException.FieldIssue("file",
                        "File exceeds the maximum allowed size of " + properties.getMaxFileSizeBytes() + " bytes"));
            }
        }

        AttachmentEntityType entityType = AttachmentEntityType.parse(entityTypeRaw);
        UUID entityId = parseEntityId(entityIdRaw, entityType, issues);

        if (!issues.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Invalid attachment upload request", issues);
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Unable to read the uploaded file");
        }

        UUID id = UUID.randomUUID();
        String contentType = ALLOWED_TYPES.get(extension);
        String storageKey = entityType.name() + "/" + entityId + "/" + id + "/" + safeKeyName(fileName);
        StoredObject stored = fileStorage.put(storageKey, content, contentType);

        DocumentAttachment attachment = new DocumentAttachment(entityType.name(), entityId, fileName, contentType,
                stored.sizeBytes(), stored.bucket(), stored.key(), sha256(content), uploaderId);
        attachment.setId(id);
        repository.saveAndFlush(attachment);
        return toResponse(attachment);
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> list(String entityTypeRaw, String entityIdRaw) {
        List<DocumentAttachment> attachments;
        if (entityTypeRaw != null && !entityTypeRaw.isBlank() && entityIdRaw != null && !entityIdRaw.isBlank()) {
            AttachmentEntityType entityType = AttachmentEntityType.parse(entityTypeRaw);
            UUID entityId = parseEntityId(entityIdRaw, entityType, new ArrayList<>());
            attachments = repository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc(entityType.name(), entityId);
        } else {
            attachments = repository.findAllByOrderByCreatedAtDesc();
        }
        return attachments.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AttachmentDownload download(UUID id) {
        DocumentAttachment attachment = repository.findById(id).orElseThrow(() -> new AppException(
                ErrorCode.RESOURCE_NOT_FOUND, "Attachment " + id + " was not found"));
        byte[] content = fileStorage.get(attachment.getStorageKey());
        if (content == null) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                    "Attachment file is missing from storage for attachment " + id);
        }
        return new AttachmentDownload(content, attachment.getFileName(), attachment.getContentType());
    }

    // ---------------------------------------------------------------- helpers

    private UUID parseEntityId(String raw, AttachmentEntityType entityType,
                               List<AppException.FieldIssue> issues) {
        if (raw == null || raw.isBlank()) {
            if (entityType == AttachmentEntityType.OTHER) {
                return NIL_UUID;
            }
            issues.add(new AppException.FieldIssue("entityId", "entityId is required"));
            return NIL_UUID;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            issues.add(new AppException.FieldIssue("entityId", "entityId must be a valid UUID"));
            return NIL_UUID;
        }
    }

    private AttachmentResponse toResponse(DocumentAttachment attachment) {
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getEntityType(),
                attachment.getEntityId(),
                attachment.getFileName(),
                attachment.getContentType(),
                attachment.getSizeBytes(),
                attachment.getChecksumSha256(),
                attachment.getUploadedBy(),
                attachment.getCreatedAt(),
                "/api/v1/files/" + attachment.getId() + "/download");
    }

    private static String sanitizeFileName(String original) {
        if (original == null || original.isBlank()) {
            return "attachment";
        }
        String name = original.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\p{Cntrl}]", "").replace("..", ".").trim();
        if (name.isEmpty()) {
            return "attachment";
        }
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }

    private static String safeKeyName(String fileName) {
        return fileName.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
    }

    private static String sha256(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
