package com.gnurt.erp.modules.reporting.application;

import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.ApprovalItemResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.DashboardSummaryResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.LowStockAlertResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.OverdueInvoiceResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.TrendPointResponse;
import com.gnurt.erp.modules.reporting.infrastructure.ReportingQueryRepository;
import com.gnurt.erp.modules.reporting.infrastructure.ReportingQueryRepository.MonthFinancialsRow;
import com.gnurt.erp.modules.reporting.infrastructure.ReportingQueryRepository.MonthInvoiceCountRow;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Executive dashboard aggregation from live posted data (issue #14 — no hardcoded numbers).
 */
@Service
public class ReportingService {

    private static final int ALERT_LIMIT = 10;

    private final ReportingQueryRepository queryRepository;

    public ReportingService(ReportingQueryRepository queryRepository) {
        this.queryRepository = queryRepository;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse dashboardSummary() {
        return dashboardSummary(null);
    }

    /**
     * Executive KPI summary scoped to a branch when {@code branchCode} is supplied, otherwise
     * aggregated company-wide (issue #14 - no hardcoded numbers).
     */
    @Transactional(readOnly = true)
    public DashboardSummaryResponse dashboardSummary(String branchCode) {
        UUID branchId = resolveBranchId(branchCode);
        YearMonth month = YearMonth.now();
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();

        BigDecimal revenueMtd = queryRepository.revenueBetween(from, to, branchId);
        BigDecimal cogsMtd = queryRepository.cogsBetween(from, to, branchId);
        BigDecimal grossProfitMtd = revenueMtd.subtract(cogsMtd).setScale(4, RoundingMode.HALF_UP);

        List<LowStockAlertResponse> lowStockAlerts = queryRepository.lowStockAlerts(ALERT_LIMIT, branchId).stream()
                .map(row -> new LowStockAlertResponse(row.id(), row.warehouseCode(), row.sku(),
                        row.productName(), row.availableQty(), row.minStockLevel()))
                .toList();

        List<OverdueInvoiceResponse> overdueInvoices = queryRepository.overdueInvoices(ALERT_LIMIT, branchId).stream()
                .map(row -> new OverdueInvoiceResponse(row.id(), row.invoiceNo(), row.customerName(),
                        row.dueDate(), row.outstandingAmount(), row.daysOverdue()))
                .toList();

        return new DashboardSummaryResponse(revenueMtd, cogsMtd, grossProfitMtd,
                queryRepository.totalReceivable(branchId), queryRepository.totalPayable(branchId),
                queryRepository.overdueInvoiceCount(branchId), queryRepository.lowStockCount(branchId),
                queryRepository.pendingApprovalsCount(branchId), lowStockAlerts, overdueInvoices);
    }

    /**
     * Monthly revenue/COGS/invoice-count trend for the last {@code months} calendar months
     * (default 6). Months without posted activity are returned with zeroes so the chart always
     * has a dense, ordered series ending with the current month.
     */
    @Transactional(readOnly = true)
    public List<TrendPointResponse> dashboardTrend(int months, String branchCode) {
        if (months < 1 || months > 24) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "months must be between 1 and 24",
                    List.of(new AppException.FieldIssue("months", "Must be between 1 and 24")));
        }
        UUID branchId = resolveBranchId(branchCode);
        YearMonth end = YearMonth.now();
        YearMonth start = end.minusMonths(months - 1L);
        LocalDate from = start.atDay(1);
        LocalDate to = end.atEndOfMonth();

        Map<String, MonthFinancialsRow> financials = new HashMap<>();
        for (MonthFinancialsRow row : queryRepository.monthlyRevenueAndCogs(from, to, branchId)) {
            financials.put(row.month(), row);
        }
        Map<String, Long> invoiceCounts = new HashMap<>();
        for (MonthInvoiceCountRow row : queryRepository.monthlyInvoiceCounts(from, to, branchId)) {
            invoiceCounts.put(row.month(), row.invoiceCount());
        }

        List<TrendPointResponse> trend = new ArrayList<>(months);
        for (YearMonth cursor = start; !cursor.isAfter(end); cursor = cursor.plusMonths(1)) {
            String key = cursor.toString();
            MonthFinancialsRow financial = financials.get(key);
            BigDecimal revenue = financial == null ? zero() : financial.revenue();
            BigDecimal cogs = financial == null ? zero() : financial.cogs();
            BigDecimal grossProfit = revenue.subtract(cogs).setScale(4, RoundingMode.HALF_UP);
            trend.add(new TrendPointResponse(key, revenue, cogs, grossProfit,
                    invoiceCounts.getOrDefault(key, 0L)));
        }
        return trend;
    }

    private UUID resolveBranchId(String branchCode) {
        if (branchCode == null || branchCode.isBlank()) {
            return null;
        }
        String normalized = branchCode.trim().toUpperCase(Locale.ROOT);
        return queryRepository.findBranchIdByCode(normalized)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Branch '" + branchCode + "' was not found"));
    }

    private BigDecimal zero() {
        return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    /**
     * Unified approvals inbox: pending PR, PO, SO, stock adjustments and sales returns, filtered
     * to the document types the current user actually has permission to approve (issue #32).
     */
    @Transactional(readOnly = true)
    public List<ApprovalItemResponse> approvalsPending() {
        Set<String> authorities = currentAuthorities();
        List<ApprovalItemResponse> items = new ArrayList<>();

        if (authorities.contains("purchasing:pr:approve")) {
            items.addAll(mapRows("PR", queryRepository.pendingPrs()));
        }
        if (authorities.contains("purchasing:po:approve")) {
            items.addAll(mapRows("PO", queryRepository.pendingPos()));
        }
        if (authorities.contains("sales:order:approve")) {
            items.addAll(mapRows("SO", queryRepository.pendingSos()));
        }
        if (authorities.contains("inventory:adjustment:approve")) {
            items.addAll(mapRows("STOCK_ADJUSTMENT", queryRepository.pendingAdjustments()));
        }
        if (authorities.contains("sales:return:approve")) {
            items.addAll(mapRows("SALES_RETURN", queryRepository.pendingSalesReturns()));
        }
        if (authorities.contains("hrm:leave:approve")) {
            items.addAll(mapRows("LEAVE_REQUEST", queryRepository.pendingLeaveRequests()));
        }

        items.sort(Comparator.comparing(ApprovalItemResponse::submittedDate,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return items;
    }

    private List<ApprovalItemResponse> mapRows(String docType, List<Map<String, Object>> rows) {
        return rows.stream().map(row -> new ApprovalItemResponse(
                (UUID) row.get("id"),
                docType,
                (String) row.get("doc_no"),
                (String) row.get("requester"),
                toLocalDate(row.get("doc_date")),
                toDecimal(row.get("amount")),
                (String) row.get("status"))).toList();
    }

    private LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        if (value instanceof Date date) {
            return date.toLocalDate();
        }
        return null;
    }

    private BigDecimal toDecimal(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.setScale(4, RoundingMode.HALF_UP);
        }
        return new BigDecimal(value.toString()).setScale(4, RoundingMode.HALF_UP);
    }

    private Set<String> currentAuthorities() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return Set.of();
        }
        return authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .collect(java.util.stream.Collectors.toSet());
    }
}
