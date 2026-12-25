package com.gnurt.erp.modules.reporting.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Read payloads for /api/v1/reporting (matches frontend/src/api/reportingApi.ts).
 */
public final class ReportingDtos {

    private ReportingDtos() {
    }

    public record LowStockAlertResponse(
            UUID id,
            String warehouseCode,
            String sku,
            String productName,
            BigDecimal availableQty,
            BigDecimal minStockLevel) {
    }

    public record OverdueInvoiceResponse(
            UUID id,
            String invoiceNo,
            String customerName,
            LocalDate dueDate,
            BigDecimal outstandingAmount,
            int daysOverdue) {
    }

    public record DashboardSummaryResponse(
            BigDecimal revenueMtd,
            BigDecimal cogsMtd,
            BigDecimal grossProfitMtd,
            BigDecimal arTotal,
            BigDecimal apTotal,
            int overdueArCount,
            int lowStockCount,
            int pendingApprovalsCount,
            List<LowStockAlertResponse> lowStockAlerts,
            List<OverdueInvoiceResponse> overdueInvoices) {
    }

    public record TrendPointResponse(
            String month,
            BigDecimal revenue,
            BigDecimal cogs,
            BigDecimal grossProfit,
            long invoiceCount) {
    }

    public record ApprovalItemResponse(
            UUID id,
            String docType,
            String docNo,
            String requesterOrPartner,
            LocalDate submittedDate,
            BigDecimal amount,
            String status) {
    }
}
