package com.gnurt.erp.modules.accounting.api;

import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.AgingRowResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.GeneralLedgerRowResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.ProfitAndLossResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.TrialBalanceRowResponse;
import com.gnurt.erp.modules.accounting.application.AccountingService;
import com.gnurt.erp.modules.accounting.application.FinancialReportService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounting/reports")
@PreAuthorize("hasAuthority('accounting:report:read')")
@Tag(name = "Accounting - Reports")
public class AccountingReportController {

    private final AccountingService accountingService;
    private final FinancialReportService financialReportService;

    public AccountingReportController(AccountingService accountingService,
                                      FinancialReportService financialReportService) {
        this.accountingService = accountingService;
        this.financialReportService = financialReportService;
    }

    @GetMapping("/trial-balance")
    @Operation(summary = "Trial balance from all POSTED journal entries (total debits equal total credits)")
    public ApiResponse<List<TrialBalanceRowResponse>> trialBalance() {
        return ApiResponse.ok(accountingService.trialBalance());
    }

    @GetMapping("/general-ledger")
    @Operation(summary = "Posted journal lines with a running balance per account")
    public ApiResponse<List<GeneralLedgerRowResponse>> generalLedger(
            @RequestParam(required = false) UUID accountId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ApiResponse.ok(financialReportService.generalLedger(accountId, fromDate, toDate));
    }

    @GetMapping("/profit-and-loss")
    @Operation(summary = "Revenue − sales returns − COGS − operating expenses = net profit")
    public ApiResponse<ProfitAndLossResponse> profitAndLoss(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ApiResponse.ok(financialReportService.profitAndLoss(fromDate, toDate));
    }

    @GetMapping("/ar-aging")
    @Operation(summary = "Accounts receivable aging buckets per customer")
    public ApiResponse<List<AgingRowResponse>> arAging() {
        return ApiResponse.ok(financialReportService.arAging());
    }

    @GetMapping("/ap-aging")
    @Operation(summary = "Accounts payable aging buckets per supplier")
    public ApiResponse<List<AgingRowResponse>> apAging() {
        return ApiResponse.ok(financialReportService.apAging());
    }
}
