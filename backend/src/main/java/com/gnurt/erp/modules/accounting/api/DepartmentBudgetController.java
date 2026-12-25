package com.gnurt.erp.modules.accounting.api;

import com.gnurt.erp.modules.accounting.api.dto.BudgetDtos.BudgetVsActualRowDto;
import com.gnurt.erp.modules.accounting.api.dto.BudgetDtos.DepartmentBudgetDto;
import com.gnurt.erp.modules.accounting.api.dto.BudgetDtos.SaveBudgetRequest;
import com.gnurt.erp.modules.accounting.application.DepartmentBudgetService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Departmental budget endpoints (issue #107, docs/04-api-conventions.md).
 */
@RestController
@RequestMapping("/api/v1/accounting/budgets")
@Tag(name = "Accounting - Departmental Budgets")
public class DepartmentBudgetController {

    private final DepartmentBudgetService budgetService;

    public DepartmentBudgetController(DepartmentBudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:report:read')")
    @Operation(summary = "List departmental budgets (optional fiscalPeriodId and departmentId filters)")
    public ApiResponse<List<DepartmentBudgetDto>> list(
            @RequestParam(required = false) UUID fiscalPeriodId,
            @RequestParam(required = false) UUID departmentId) {
        return ApiResponse.ok(budgetService.list(fiscalPeriodId, departmentId));
    }

    @GetMapping("/vs-actual")
    @PreAuthorize("hasAuthority('accounting:report:read')")
    @Operation(summary = "Budget vs actual utilization per department/account with OK / WARNING / EXCEEDED status")
    public ApiResponse<List<BudgetVsActualRowDto>> vsActual(
            @RequestParam(required = false) UUID fiscalPeriodId,
            @RequestParam(required = false) UUID departmentId) {
        return ApiResponse.ok(budgetService.vsActual(fiscalPeriodId, departmentId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:period:manage')")
    @Operation(summary = "Create a departmental budget for a fiscal period and expense account")
    public ResponseEntity<ApiResponse<DepartmentBudgetDto>> create(@Valid @RequestBody SaveBudgetRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(budgetService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:period:manage')")
    @Operation(summary = "Update a departmental budget (optimistic locking via version)")
    public ApiResponse<DepartmentBudgetDto> update(@PathVariable UUID id,
                                                   @Valid @RequestBody SaveBudgetRequest request) {
        return ApiResponse.ok(budgetService.update(id, request));
    }
}
