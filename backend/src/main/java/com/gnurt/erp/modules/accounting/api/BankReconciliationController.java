package com.gnurt.erp.modules.accounting.api;

import com.gnurt.erp.modules.accounting.api.dto.BankReconciliationDtos.BankStatementDto;
import com.gnurt.erp.modules.accounting.api.dto.BankReconciliationDtos.BankStatementLineDto;
import com.gnurt.erp.modules.accounting.api.dto.BankReconciliationDtos.ReconcileBankLinesRequest;
import com.gnurt.erp.modules.accounting.api.dto.BankReconciliationDtos.ReconcileBankLinesResult;
import com.gnurt.erp.modules.accounting.application.BankReconciliationService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Bank statement CSV import and auto-reconciliation endpoints (issue #106).
 */
@RestController
@RequestMapping("/api/v1/accounting/bank-reconciliation")
@Tag(name = "Accounting - Bank Reconciliation")
public class BankReconciliationController {

    private final BankReconciliationService reconciliationService;

    public BankReconciliationController(BankReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @GetMapping("/statements")
    @PreAuthorize("hasAnyAuthority('accounting:payment:write','accounting:report:read')")
    @Operation(summary = "List imported bank statements")
    public ApiResponse<List<BankStatementDto>> listStatements() {
        return ApiResponse.ok(reconciliationService.listStatements());
    }

    @GetMapping("/statements/{id}/lines")
    @PreAuthorize("hasAnyAuthority('accounting:payment:write','accounting:report:read')")
    @Operation(summary = "List the transaction lines of a bank statement with match suggestions")
    public ApiResponse<List<BankStatementLineDto>> listLines(@PathVariable UUID id) {
        return ApiResponse.ok(reconciliationService.listLines(id));
    }

    @PostMapping(value = "/import-csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('accounting:payment:write','accounting:report:read')")
    @Operation(summary = "Import a CSV bank statement (transaction_date,reference,description,amount)")
    public ResponseEntity<ApiResponse<BankStatementDto>> importCsv(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "1020") String accountCode) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(reconciliationService.importCsv(file, accountCode), "Created"));
    }

    @PostMapping("/reconcile")
    @PreAuthorize("hasAnyAuthority('accounting:payment:write','accounting:report:read')")
    @Operation(summary = "Reconcile statement lines: posts POSTED payments (idempotent per line) and marks lines RECONCILED")
    public ApiResponse<ReconcileBankLinesResult> reconcile(
            @Valid @RequestBody ReconcileBankLinesRequest request,
            Authentication authentication) {
        UUID actorId = null;
        if (authentication != null && authentication.getName() != null) {
            try {
                actorId = UUID.fromString(authentication.getName());
            } catch (IllegalArgumentException ignored) {
                actorId = null;
            }
        }
        return ApiResponse.ok(reconciliationService.reconcile(request, actorId));
    }
}
