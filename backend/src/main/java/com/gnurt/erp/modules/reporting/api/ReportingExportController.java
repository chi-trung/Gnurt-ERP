package com.gnurt.erp.modules.reporting.api;

import com.gnurt.erp.modules.reporting.application.ExcelExportService;
import com.gnurt.erp.modules.reporting.application.ExcelExportService.WorkbookExport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

/**
 * Excel export endpoints (issue #33, docs/04-api-conventions.md §3 /reporting/exports/*).
 */
@RestController
@RequestMapping("/api/v1/reporting/exports")
@Tag(name = "Reporting - Excel Exports")
public class ReportingExportController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ExcelExportService exportService;

    public ReportingExportController(ExcelExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping("/sales-summary")
    @PreAuthorize("hasAuthority('reporting:export:execute')")
    @Operation(summary = "Export posted sales per customer as an .xlsx workbook")
    public ResponseEntity<byte[]> salesSummary(
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(required = false) UUID warehouseId) {
        LocalDate from = fromDate != null ? fromDate : YearMonth.now().atDay(1);
        LocalDate to = toDate != null ? toDate : LocalDate.now();
        return xlsxResponse(exportService.salesSummary(from, to, warehouseId));
    }

    @GetMapping("/inventory-valuation")
    @PreAuthorize("hasAuthority('reporting:export:execute')")
    @Operation(summary = "Export current inventory valuation (moving average cost) as an .xlsx workbook")
    public ResponseEntity<byte[]> inventoryValuation(
            @RequestParam(required = false) LocalDate asOfDate,
            @RequestParam(required = false) UUID warehouseId) {
        LocalDate asOf = asOfDate != null ? asOfDate : LocalDate.now();
        return xlsxResponse(exportService.inventoryValuation(asOf, warehouseId));
    }

    @GetMapping("/trial-balance")
    @PreAuthorize("hasAuthority('reporting:export:execute')")
    @Operation(summary = "Export the posted trial balance as an .xlsx workbook")
    public ResponseEntity<byte[]> trialBalance(
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate) {
        LocalDate from = fromDate != null ? fromDate : YearMonth.now().atDay(1);
        LocalDate to = toDate != null ? toDate : LocalDate.now();
        return xlsxResponse(exportService.trialBalance(from, to));
    }

    private ResponseEntity<byte[]> xlsxResponse(WorkbookExport export) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + export.fileName() + "\"")
                .body(export.content());
    }
}
