package com.gnurt.erp.modules.reporting.api;

import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.ApprovalItemResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.DashboardSummaryResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.TrendPointResponse;
import com.gnurt.erp.modules.reporting.application.ReportingService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/reporting")
@Tag(name = "Reporting")
public class ReportingController {

    private final ReportingService reportingService;

    public ReportingController(ReportingService reportingService) {
        this.reportingService = reportingService;
    }

    @GetMapping("/dashboard/summary")
    @PreAuthorize("hasAuthority('reporting:dashboard:read')")
    @Operation(summary = "Executive KPI dashboard aggregated from live posted data "
            + "(optional branchCode scopes every KPI to one branch)")
    public ApiResponse<DashboardSummaryResponse> dashboardSummary(
            @RequestParam(required = false) String branchCode) {
        return ApiResponse.ok(reportingService.dashboardSummary(branchCode));
    }

    @GetMapping("/dashboard/trend")
    @PreAuthorize("hasAuthority('reporting:dashboard:read')")
    @Operation(summary = "Monthly revenue, COGS, gross profit and invoice count trend "
            + "(dense last N months, zero-filled, optional branchCode)")
    public ApiResponse<List<TrendPointResponse>> dashboardTrend(
            @RequestParam(defaultValue = "6") int months,
            @RequestParam(required = false) String branchCode) {
        return ApiResponse.ok(reportingService.dashboardTrend(months, branchCode));
    }

    @GetMapping("/approvals/pending")
    @PreAuthorize("hasAuthority('reporting:dashboard:read')")
    @Operation(summary = "Unified approvals inbox: pending PR, PO, SO, stock adjustments and sales returns the user may approve")
    public ApiResponse<List<ApprovalItemResponse>> pendingApprovals() {
        return ApiResponse.ok(reportingService.approvalsPending());
    }
}
