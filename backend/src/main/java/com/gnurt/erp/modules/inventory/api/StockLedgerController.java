package com.gnurt.erp.modules.inventory.api;

import com.gnurt.erp.modules.inventory.api.dto.InventoryDtos.StockLedgerResponse;
import com.gnurt.erp.modules.inventory.application.InventoryQueryService;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/ledger")
@Tag(name = "Inventory - Stock Ledger")
public class StockLedgerController {

    private final InventoryQueryService queryService;

    public StockLedgerController(InventoryQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('inventory:stock:read')")
    @Operation(summary = "Read the append-only stock ledger (movement type, date range and warehouse filters)")
    public ApiResponse<PageResponse<StockLedgerResponse>> list(
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) MovementType movementType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @PageableDefault(size = 20, sort = "movementDate", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(queryService.listLedger(warehouseId, productId, movementType, fromDate, toDate, pageable));
    }
}
