package com.gnurt.erp.modules.accounting.api;

import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.CreateFiscalPeriodRequest;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.FiscalPeriodResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.PeriodActionRequest;
import com.gnurt.erp.modules.accounting.application.FiscalPeriodService;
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
@RequestMapping("/api/v1/accounting/fiscal-periods")
@Tag(name = "Accounting - Fiscal Periods")
public class FiscalPeriodController {

    private final FiscalPeriodService periodService;

    public FiscalPeriodController(FiscalPeriodService periodService) {
        this.periodService = periodService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:journal:read')")
    @Operation(summary = "List fiscal periods ordered by start date")
    public ApiResponse<List<FiscalPeriodResponse>> list() {
        return ApiResponse.ok(periodService.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:period:manage')")
    @Operation(summary = "Create a fiscal period")
    public ResponseEntity<ApiResponse<FiscalPeriodResponse>> create(
            @Valid @RequestBody CreateFiscalPeriodRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(periodService.create(request), "Created"));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAuthority('accounting:period:manage')")
    @Operation(summary = "Close a fiscal period (blocks any posting inside it)")
    public ApiResponse<FiscalPeriodResponse> close(@PathVariable UUID id,
                                                   @RequestBody(required = false) PeriodActionRequest request) {
        UUID actorId = UUID.fromString(authenticationName());
        return ApiResponse.ok(periodService.close(id, request == null ? null : request.reason(), actorId));
    }

    @PostMapping("/{id}/reopen")
    @PreAuthorize("hasAuthority('accounting:period:manage')")
    @Operation(summary = "Reopen a closed fiscal period")
    public ApiResponse<FiscalPeriodResponse> reopen(@PathVariable UUID id) {
        return ApiResponse.ok(periodService.reopen(id));
    }

    private String authenticationName() {
        Authentication authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }
}
