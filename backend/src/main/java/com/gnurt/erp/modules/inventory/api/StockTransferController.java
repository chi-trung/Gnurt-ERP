package com.gnurt.erp.modules.inventory.api;

import com.gnurt.erp.modules.inventory.api.dto.TransferDtos.SaveTransferRequest;
import com.gnurt.erp.modules.inventory.api.dto.TransferDtos.TransferResponse;
import com.gnurt.erp.modules.inventory.application.StockTransferService;
import com.gnurt.erp.modules.inventory.domain.TransferStatus;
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
@RequestMapping("/api/v1/inventory/transfers")
@Tag(name = "Inventory - Stock Transfers")
public class StockTransferController {

    private final StockTransferService transferService;

    public StockTransferController(StockTransferService transferService) {
        this.transferService = transferService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('inventory:stock:read')")
    @Operation(summary = "Server-paginated inter-warehouse stock transfers")
    public ApiResponse<PageResponse<TransferResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) TransferStatus status,
            @RequestParam(required = false) UUID warehouseId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(transferService.list(search, status, warehouseId, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:stock:read')")
    @Operation(summary = "Get a stock transfer with its lines")
    public ApiResponse<TransferResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(transferService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('inventory:transfer:write')")
    @Operation(summary = "Create a DRAFT stock transfer")
    public ResponseEntity<ApiResponse<TransferResponse>> create(
            @Valid @RequestBody SaveTransferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(transferService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:transfer:write')")
    @Operation(summary = "Update a DRAFT transfer and replace its lines")
    public ApiResponse<TransferResponse> update(@PathVariable UUID id,
                                                @Valid @RequestBody SaveTransferRequest request) {
        return ApiResponse.ok(transferService.update(id, request));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAuthority('inventory:transfer:write')")
    @Operation(summary = "Complete the transfer: move stock at source MAC and recalculate destination MAC")
    public ApiResponse<TransferResponse> complete(@PathVariable UUID id) {
        return ApiResponse.ok(transferService.complete(id));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('inventory:transfer:write')")
    @Operation(summary = "Cancel a DRAFT transfer")
    public ApiResponse<TransferResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(transferService.cancel(id));
    }
}
