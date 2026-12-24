package com.gnurt.erp.modules.inventory.api;

import com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.AdjustmentResponse;
import com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.RejectAdjustmentRequest;
import com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.SaveAdjustmentRequest;
import com.gnurt.erp.modules.inventory.application.StockAdjustmentService;
import com.gnurt.erp.modules.inventory.domain.AdjustmentStatus;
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
@RequestMapping("/api/v1/inventory/adjustments")
@Tag(name = "Inventory - Stock Adjustments")
public class StockAdjustmentController {

    private final StockAdjustmentService adjustmentService;

    public StockAdjustmentController(StockAdjustmentService adjustmentService) {
        this.adjustmentService = adjustmentService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('inventory:stock:read')")
    @Operation(summary = "Server-paginated stock adjustments")
    public ApiResponse<PageResponse<AdjustmentResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) AdjustmentStatus status,
            @RequestParam(required = false) UUID warehouseId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(adjustmentService.list(search, status, warehouseId, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:stock:read')")
    @Operation(summary = "Get a stock adjustment with its lines")
    public ApiResponse<AdjustmentResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(adjustmentService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('inventory:adjustment:write')")
    @Operation(summary = "Create a DRAFT stock adjustment (a non-empty reason is mandatory)")
    public ResponseEntity<ApiResponse<AdjustmentResponse>> create(
            @Valid @RequestBody SaveAdjustmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(adjustmentService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:adjustment:write')")
    @Operation(summary = "Update a DRAFT adjustment and replace its lines")
    public ApiResponse<AdjustmentResponse> update(@PathVariable UUID id,
                                                  @Valid @RequestBody SaveAdjustmentRequest request) {
        return ApiResponse.ok(adjustmentService.update(id, request));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('inventory:adjustment:write')")
    @Operation(summary = "Submit for approval: snapshots system quantities and variances")
    public ApiResponse<AdjustmentResponse> submit(@PathVariable UUID id) {
        return ApiResponse.ok(adjustmentService.submit(id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('inventory:adjustment:approve')")
    @Operation(summary = "Approve the adjustment: posts stock movements and the GL instruction")
    public ApiResponse<AdjustmentResponse> approve(@PathVariable UUID id, Authentication authentication) {
        UUID approverId = UUID.fromString(authentication.getName());
        return ApiResponse.ok(adjustmentService.approve(id, approverId));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('inventory:adjustment:approve')")
    @Operation(summary = "Reject the adjustment (a reason is required)")
    public ApiResponse<AdjustmentResponse> reject(@PathVariable UUID id,
                                                  @Valid @RequestBody RejectAdjustmentRequest request) {
        return ApiResponse.ok(adjustmentService.reject(id, request.reason()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('inventory:adjustment:write')")
    @Operation(summary = "Cancel a DRAFT or PENDING_APPROVAL adjustment")
    public ApiResponse<AdjustmentResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(adjustmentService.cancel(id));
    }
}
