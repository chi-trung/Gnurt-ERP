package com.gnurt.erp.modules.purchasing.api;

import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PurchaseOrderResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.ReasonRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.SavePurchaseOrderRequest;
import com.gnurt.erp.modules.purchasing.application.PurchaseOrderService;
import com.gnurt.erp.modules.purchasing.domain.PoStatus;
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
@RequestMapping("/api/v1/purchasing/orders")
@Tag(name = "Purchasing - Purchase Orders")
public class PurchaseOrderController {

    private final PurchaseOrderService orderService;

    public PurchaseOrderController(PurchaseOrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('purchasing:po:read')")
    @Operation(summary = "Server-paginated purchase orders")
    public ApiResponse<PageResponse<PurchaseOrderResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) PoStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(orderService.list(search, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('purchasing:po:read')")
    @Operation(summary = "Get a purchase order with its lines and totals")
    public ApiResponse<PurchaseOrderResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(orderService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('purchasing:po:write')")
    @Operation(summary = "Create a DRAFT purchase order")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> create(
            @Valid @RequestBody SavePurchaseOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(orderService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('purchasing:po:write')")
    @Operation(summary = "Update a DRAFT/REJECTED purchase order (recalculates totals)")
    public ApiResponse<PurchaseOrderResponse> update(@PathVariable UUID id,
                                                     @Valid @RequestBody SavePurchaseOrderRequest request) {
        return ApiResponse.ok(orderService.update(id, request));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('purchasing:po:write')")
    @Operation(summary = "Submit the purchase order for approval")
    public ApiResponse<PurchaseOrderResponse> submit(@PathVariable UUID id) {
        return ApiResponse.ok(orderService.submit(id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('purchasing:po:approve')")
    @Operation(summary = "Approve the purchase order (records approved_by / approved_at)")
    public ApiResponse<PurchaseOrderResponse> approve(@PathVariable UUID id, Authentication authentication) {
        return ApiResponse.ok(orderService.approve(id, actorId(authentication)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('purchasing:po:approve')")
    @Operation(summary = "Reject the purchase order (reason required)")
    public ApiResponse<PurchaseOrderResponse> reject(@PathVariable UUID id,
                                                     @Valid @RequestBody ReasonRequest request,
                                                     Authentication authentication) {
        return ApiResponse.ok(orderService.reject(id, actorId(authentication), request.reason()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('purchasing:po:write')")
    @Operation(summary = "Cancel a purchase order (blocked once a goods receipt is confirmed)")
    public ApiResponse<PurchaseOrderResponse> cancel(@PathVariable UUID id,
                                                     @Valid @RequestBody ReasonRequest request) {
        return ApiResponse.ok(orderService.cancel(id, request.reason()));
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }
}
