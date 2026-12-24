package com.gnurt.erp.modules.accounting.api;

import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.TrialBalanceRowResponse;
import com.gnurt.erp.modules.accounting.application.AccountingService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/accounting/reports")
@Tag(name = "Accounting - Reports")
public class AccountingReportController {

    private final AccountingService accountingService;

    public AccountingReportController(AccountingService accountingService) {
        this.accountingService = accountingService;
    }

    @GetMapping("/trial-balance")
    @PreAuthorize("hasAuthority('accounting:report:read')")
    @Operation(summary = "Trial balance from all POSTED journal entries (total debits equal total credits)")
    public ApiResponse<List<TrialBalanceRowResponse>> trialBalance() {
        return ApiResponse.ok(accountingService.trialBalance());
    }
}
