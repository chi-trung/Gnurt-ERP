package com.gnurt.erp.modules.files.api;

import com.gnurt.erp.modules.files.api.dto.AttachmentDtos.AttachmentDownload;
import com.gnurt.erp.modules.files.api.dto.AttachmentDtos.AttachmentResponse;
import com.gnurt.erp.modules.files.application.FileAttachmentService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * Document attachment endpoints (issue #34, docs/04-api-conventions.md §3 /files).
 */
@RestController
@RequestMapping("/api/v1/files")
@Tag(name = "Files - Document Attachments")
public class FileAttachmentController {

    private final FileAttachmentService attachmentService;

    public FileAttachmentController(FileAttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('shared:file:upload')")
    @Operation(summary = "Upload a supporting document (PDF/PNG/JPG/XLSX, <= 10 MB) into object storage")
    public ResponseEntity<ApiResponse<AttachmentResponse>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("entityType") String entityType,
            @RequestParam(value = "entityId", required = false) String entityId,
            Authentication authentication) {
        UUID uploaderId = currentUserId(authentication);
        AttachmentResponse response = attachmentService.upload(file, entityType, entityId, uploaderId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Created"));
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasAuthority('shared:file:read')")
    @Operation(summary = "Download a previously uploaded attachment")
    public ResponseEntity<byte[]> download(@PathVariable UUID id) {
        AttachmentDownload download = attachmentService.download(id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .contentLength(download.content().length)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(download.content());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('shared:file:read')")
    @Operation(summary = "List attachments, optionally filtered by entityType and entityId")
    public ApiResponse<List<AttachmentResponse>> list(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String entityId) {
        return ApiResponse.ok(attachmentService.list(entityType, entityId));
    }

    private UUID currentUserId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException ex) {
            // principal may be the e-mail depending on the JWT converter
            return null;
        }
    }
}
