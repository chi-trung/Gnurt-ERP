package com.gnurt.erp.modules.hrm.api;

import com.gnurt.erp.modules.hrm.api.dto.PayrollDtos.GeneratePayrollRequest;
import com.gnurt.erp.modules.hrm.api.dto.PayrollDtos.PayrollRunResponse;
import com.gnurt.erp.modules.hrm.application.PayrollService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/hrm/payroll-runs")
@Tag(name = "HRM - Payroll Runs")
public class PayrollRunController {

    private final PayrollService payrollService;

    public PayrollRunController(PayrollService payrollService) {
        this.payrollService = payrollService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('hrm:employee:read')")
    @Operation(summary = "List payroll runs (newest period first)")
    public ApiResponse<List<PayrollRunResponse>> list() {
        return ApiResponse.ok(payrollService.list());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('hrm:employee:read')")
    @Operation(summary = "Get a payroll run with its employee lines")
    public ApiResponse<PayrollRunResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(payrollService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('hrm:payroll:write')")
    @Operation(summary = "Generate a DRAFT payroll run for a period month (YYYY-MM)")
    public ResponseEntity<ApiResponse<PayrollRunResponse>> generate(
            @Valid @RequestBody GeneratePayrollRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(payrollService.generate(request), "Created"));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('hrm:payroll:approve')")
    @Operation(summary = "Approve the payroll run (locks figures)")
    public ApiResponse<PayrollRunResponse> approve(@PathVariable UUID id, Authentication authentication) {
        UUID actorId = authentication == null ? null : UUID.fromString(authentication.getName());
        return ApiResponse.ok(payrollService.approve(id, actorId));
    }

    @PostMapping("/{id}/post")
    @PreAuthorize("hasAuthority('hrm:payroll:approve')")
    @Operation(summary = "Post the payroll accrual: DR 5110 / CR 2210 + CR 2220")
    public ApiResponse<PayrollRunResponse> post(@PathVariable UUID id) {
        return ApiResponse.ok(payrollService.post(id));
    }

    @PostMapping("/{id}/pay")
    @PreAuthorize("hasAuthority('hrm:payroll:approve')")
    @Operation(summary = "Pay the net salaries: DR 2210 / CR 1020")
    public ApiResponse<PayrollRunResponse> pay(@PathVariable UUID id) {
        return ApiResponse.ok(payrollService.pay(id));
    }
}
