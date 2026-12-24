package com.gnurt.erp.modules.identity.api;

import com.gnurt.erp.modules.identity.api.dto.AuditLogDtos.AuditLogResponse;
import com.gnurt.erp.modules.identity.application.AuditLogService;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Read-only audit trail endpoint. There is deliberately no write/update/delete mapping:
 * rows are append-only (docs/design/issue-21-audit-log-api.md).
 */
@RestController
@RequestMapping("/api/v1/identity/audit-logs")
@PreAuthorize("hasAuthority('identity:audit:read')")
@Tag(name = "Identity - Audit Logs", description = "Immutable audit trail query API")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @Operation(summary = "Query audit logs (newest first) filtered by entity, actor, action or date range")
    public ApiResponse<PageResponse<AuditLogResponse>> search(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(auditLogService.search(entityType, entityId, actorId, action, fromDate, toDate, pageable));
    }
}
