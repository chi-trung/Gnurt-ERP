package com.gnurt.erp.modules.reporting.application;

import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.ApprovalItemResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.DashboardSummaryResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.LowStockAlertResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.OverdueInvoiceResponse;
import com.gnurt.erp.modules.reporting.infrastructure.ReportingQueryRepository;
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
import java.util.List;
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
        YearMonth month = YearMonth.now();
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();

        BigDecimal revenueMtd = queryRepository.revenueBetween(from, to);
        BigDecimal cogsMtd = queryRepository.cogsBetween(from, to);
        BigDecimal grossProfitMtd = revenueMtd.subtract(cogsMtd).setScale(4, RoundingMode.HALF_UP);

        List<LowStockAlertResponse> lowStockAlerts = queryRepository.lowStockAlerts(ALERT_LIMIT).stream()
                .map(row -> new LowStockAlertResponse(row.id(), row.warehouseCode(), row.sku(),
                        row.productName(), row.availableQty(), row.minStockLevel()))
                .toList();

        List<OverdueInvoiceResponse> overdueInvoices = queryRepository.overdueInvoices(ALERT_LIMIT).stream()
                .map(row -> new OverdueInvoiceResponse(row.id(), row.invoiceNo(), row.customerName(),
                        row.dueDate(), row.outstandingAmount(), row.daysOverdue()))
                .toList();

        return new DashboardSummaryResponse(revenueMtd, cogsMtd, grossProfitMtd,
                queryRepository.totalReceivable(), queryRepository.totalPayable(),
                queryRepository.overdueInvoiceCount(), queryRepository.lowStockCount(),
                queryRepository.pendingApprovalsCount(), lowStockAlerts, overdueInvoices);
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
