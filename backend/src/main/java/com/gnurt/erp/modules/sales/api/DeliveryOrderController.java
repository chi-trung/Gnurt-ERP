package com.gnurt.erp.modules.sales.api;

import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.DeliveryOrderResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SaveDoRequest;
import com.gnurt.erp.modules.sales.application.DeliveryOrderService;
import com.gnurt.erp.modules.sales.domain.DeliveryOrderStatus;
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
@RequestMapping("/api/v1/inventory/dos")
@Tag(name = "Sales - Delivery Orders")
public class DeliveryOrderController {

    private final DeliveryOrderService deliveryOrderService;

    public DeliveryOrderController(DeliveryOrderService deliveryOrderService) {
        this.deliveryOrderService = deliveryOrderService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('sales:order:read','inventory:stock:read')")
    @Operation(summary = "Server-paginated delivery orders")
    public ApiResponse<PageResponse<DeliveryOrderResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) DeliveryOrderStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(deliveryOrderService.list(search, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('sales:order:read','inventory:stock:read')")
    @Operation(summary = "Get a delivery order with its lines")
    public ApiResponse<DeliveryOrderResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(deliveryOrderService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('inventory:do:write')")
    @Operation(summary = "Create a DRAFT delivery order against an approved sales order")
    public ResponseEntity<ApiResponse<DeliveryOrderResponse>> create(@Valid @RequestBody SaveDoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(deliveryOrderService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:do:write')")
    @Operation(summary = "Update a DRAFT delivery order")
    public ApiResponse<DeliveryOrderResponse> update(@PathVariable UUID id,
                                                     @Valid @RequestBody SaveDoRequest request) {
        return ApiResponse.ok(deliveryOrderService.update(id, request));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('inventory:do:confirm')")
    @Operation(summary = "Confirm delivery: issue reserved stock at MAC and post DR 5010 / CR 1200")
    public ApiResponse<DeliveryOrderResponse> confirm(@PathVariable UUID id, Authentication authentication) {
        return ApiResponse.ok(deliveryOrderService.confirm(id, actorId(authentication)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('inventory:do:write')")
    @Operation(summary = "Cancel a DRAFT delivery order")
    public ApiResponse<DeliveryOrderResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(deliveryOrderService.cancel(id));
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }
}
