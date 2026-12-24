package com.gnurt.erp.modules.inventory.api;

import com.gnurt.erp.modules.inventory.api.dto.InventoryDtos.StockBalanceResponse;
import com.gnurt.erp.modules.inventory.application.InventoryQueryService;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/balances")
@Tag(name = "Inventory - Stock Balances")
public class StockBalanceController {

    private final InventoryQueryService queryService;

    public StockBalanceController(InventoryQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('inventory:stock:read')")
    @Operation(summary = "Server-paginated stock balances with available quantity and low-stock flag")
    public ApiResponse<PageResponse<StockBalanceResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false, defaultValue = "false") boolean lowStockOnly,
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(queryService.listBalances(search, warehouseId, lowStockOnly, pageable));
    }
}
