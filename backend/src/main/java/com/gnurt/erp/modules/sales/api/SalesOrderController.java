package com.gnurt.erp.modules.sales.api;

import com.gnurt.erp.modules.sales.api.dto.SalesDtos.ReasonRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SalesOrderResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SaveSalesOrderRequest;
import com.gnurt.erp.modules.sales.application.SalesOrderService;
import com.gnurt.erp.modules.sales.domain.SalesOrderStatus;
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
@RequestMapping("/api/v1/sales/orders")
@Tag(name = "Sales - Sales Orders")
public class SalesOrderController {

    private final SalesOrderService orderService;

    public SalesOrderController(SalesOrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Server-paginated sales orders (no cost fields for the SALES role)")
    public ApiResponse<PageResponse<SalesOrderResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) SalesOrderStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(orderService.list(search, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Get a sales order with its lines")
    public ApiResponse<SalesOrderResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(orderService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('sales:order:write')")
    @Operation(summary = "Create a DRAFT sales order")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> create(@Valid @RequestBody SaveSalesOrderRequest request,
                                                                  Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(orderService.create(request, actorId(authentication)), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('sales:order:write')")
    @Operation(summary = "Update a DRAFT/REJECTED sales order (optimistic version check)")
    public ApiResponse<SalesOrderResponse> update(@PathVariable UUID id,
                                                  @Valid @RequestBody SaveSalesOrderRequest request) {
        return ApiResponse.ok(orderService.update(id, request));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('sales:order:write')")
    @Operation(summary = "Submit the sales order for approval")
    public ApiResponse<SalesOrderResponse> submit(@PathVariable UUID id) {
        return ApiResponse.ok(orderService.submit(id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('sales:order:approve')")
    @Operation(summary = "Approve the order: credit limit check + stock reservation")
    public ApiResponse<SalesOrderResponse> approve(@PathVariable UUID id, Authentication authentication) {
        return ApiResponse.ok(orderService.approve(id, actorId(authentication)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('sales:order:approve')")
    @Operation(summary = "Reject the sales order (reason required)")
    public ApiResponse<SalesOrderResponse> reject(@PathVariable UUID id,
                                                  @Valid @RequestBody ReasonRequest request,
                                                  Authentication authentication) {
        return ApiResponse.ok(orderService.reject(id, actorId(authentication), request.reason()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('sales:order:write')")
    @Operation(summary = "Cancel the order and release reserved stock when it was APPROVED")
    public ApiResponse<SalesOrderResponse> cancel(@PathVariable UUID id,
                                                  @Valid @RequestBody ReasonRequest request) {
        return ApiResponse.ok(orderService.cancel(id, request.reason()));
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }
}
