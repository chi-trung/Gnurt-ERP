package com.gnurt.erp.modules.reporting.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Payloads for GET /api/v1/reporting/traceability (issue #110,
 * docs/design/issue-110-traceability-graph.md). Field names match
 * frontend/src/api/phase7GovApi.ts.
 */
public final class TraceabilityDtos {

    private TraceabilityDtos() {
    }

    public record TraceabilityNodeDto(
            UUID id,
            String entityType,
            String docNo,
            LocalDate date,
            String status,
            BigDecimal amount,
            String route) {
    }

    public record TraceabilityEdgeDto(
            UUID fromId,
            UUID toId,
            String relation) {
    }

    public record TraceabilityGraphDto(
            String rootType,
            UUID rootId,
            List<TraceabilityNodeDto> nodes,
            List<TraceabilityEdgeDto> edges) {
    }
}
