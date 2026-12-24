package com.gnurt.erp.modules.sales.api;

import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SalesReturnResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SaveReturnRequest;
import com.gnurt.erp.modules.sales.application.SalesReturnService;
import com.gnurt.erp.modules.sales.domain.SalesReturnStatus;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sales/returns")
@Tag(name = "Sales - Sales Returns")
public class SalesReturnController {

    private final SalesReturnService returnService;

    public SalesReturnController(SalesReturnService returnService) {
        this.returnService = returnService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Server-paginated sales returns")
    public ApiResponse<PageResponse<SalesReturnResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) SalesReturnStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(returnService.list(search, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Get a sales return with its lines")
    public ApiResponse<SalesReturnResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(returnService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('sales:return:write')")
    @Operation(summary = "Create a DRAFT sales return against a confirmed delivery order (reason required)")
    public ResponseEntity<ApiResponse<SalesReturnResponse>> create(@Valid @RequestBody SaveReturnRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(returnService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('sales:return:write')")
    @Operation(summary = "Update a DRAFT sales return")
    public ApiResponse<SalesReturnResponse> update(@PathVariable UUID id,
                                                   @Valid @RequestBody SaveReturnRequest request) {
        return ApiResponse.ok(returnService.update(id, request));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('sales:return:write')")
    @Operation(summary = "Submit the sales return for approval")
    public ApiResponse<SalesReturnResponse> submit(@PathVariable UUID id) {
        return ApiResponse.ok(returnService.submit(id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('sales:return:approve')")
    @Operation(summary = "Approve the sales return")
    public ApiResponse<SalesReturnResponse> approve(@PathVariable UUID id, Authentication authentication) {
        UUID actorId = authentication == null ? null : UUID.fromString(authentication.getName());
        return ApiResponse.ok(returnService.approve(id, actorId));
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAuthority('sales:return:write')")
    @Operation(summary = "Receive returned goods: restores stock at original DO cost and reverses COGS")
    public ApiResponse<SalesReturnResponse> receive(@PathVariable UUID id) {
        return ApiResponse.ok(returnService.receive(id));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('sales:return:write')")
    @Operation(summary = "Cancel a DRAFT or PENDING sales return")
    public ApiResponse<SalesReturnResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(returnService.cancel(id));
    }
}
