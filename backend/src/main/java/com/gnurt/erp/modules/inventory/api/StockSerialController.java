package com.gnurt.erp.modules.inventory.api;

import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.DispatchSerialsRequest;
import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.RegisterSerialsRequest;
import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.RegisterSerialsResponse;
import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.StockSerialDto;
import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.WarrantyLookupDto;
import com.gnurt.erp.modules.inventory.application.StockSerialService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Serial number & warranty endpoints (issue #105, docs/04-api-conventions.md).
 */
@RestController
@RequestMapping("/api/v1/inventory/serials")
@Tag(name = "Inventory - Serial Numbers & Warranty")
public class StockSerialController {

    private final StockSerialService serialService;

    public StockSerialController(StockSerialService serialService) {
        this.serialService = serialService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('inventory:stock:read')")
    @Operation(summary = "Server-paginated serial numbers with lifecycle filters")
    public ApiResponse<PageResponse<StockSerialDto>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(serialService.list(search, productId, warehouseId, status, pageable));
    }

    @GetMapping("/warranty/{serialNo}")
    @PreAuthorize("hasAnyAuthority('inventory:stock:read','sales:order:read')")
    @Operation(summary = "Instant warranty lookup for a serial number with remaining days")
    public ApiResponse<WarrantyLookupDto> warrantyLookup(@PathVariable String serialNo) {
        return ApiResponse.ok(serialService.warrantyLookup(serialNo));
    }

    @PostMapping("/register")
    @PreAuthorize("hasAuthority('inventory:grn:write')")
    @Operation(summary = "Bulk register serial numbers for a product/warehouse/GRN")
    public ResponseEntity<ApiResponse<RegisterSerialsResponse>> register(
            @Valid @RequestBody RegisterSerialsRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(serialService.register(request), "Created"));
    }

    @PostMapping("/dispatch")
    @PreAuthorize("hasAuthority('inventory:do:confirm')")
    @Operation(summary = "Dispatch serial numbers to a customer and stamp the warranty end date")
    public ApiResponse<List<StockSerialDto>> dispatch(@Valid @RequestBody DispatchSerialsRequest request) {
        return ApiResponse.ok(serialService.dispatch(request));
    }
}
