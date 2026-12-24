package com.gnurt.erp.modules.reporting.application;

import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.DashboardSummaryResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.LowStockAlertResponse;
import com.gnurt.erp.modules.reporting.api.dto.ReportingDtos.OverdueInvoiceResponse;
import com.gnurt.erp.modules.reporting.infrastructure.ReportingQueryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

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
}
