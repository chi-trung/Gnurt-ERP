package com.gnurt.erp.modules.reporting.api;

import com.gnurt.erp.modules.reporting.api.dto.TraceabilityDtos.TraceabilityGraphDto;
import com.gnurt.erp.modules.reporting.application.TraceabilityService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * End-to-end document traceability graph (issue #110, docs/04-api-conventions.md).
 */
@RestController
@RequestMapping("/api/v1/reporting")
@Tag(name = "Reporting - Traceability")
public class TraceabilityController {

    private final TraceabilityService traceabilityService;

    public TraceabilityController(TraceabilityService traceabilityService) {
        this.traceabilityService = traceabilityService;
    }

    @GetMapping("/traceability")
    @PreAuthorize("hasAuthority('reporting:dashboard:read')")
    @Operation(summary = "Upstream/downstream document lineage graph for PR, PO, GRN, BILL, QT, SO, DO, INVOICE or RETURN")
    public ApiResponse<TraceabilityGraphDto> graph(
            @RequestParam String entityType,
            @RequestParam UUID entityId) {
        return ApiResponse.ok(traceabilityService.graph(entityType, entityId));
    }
}
