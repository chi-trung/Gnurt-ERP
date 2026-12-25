package com.gnurt.erp.modules.sales.api;

import com.gnurt.erp.modules.sales.api.dto.PriceListDtos.PriceListDto;
import com.gnurt.erp.modules.sales.api.dto.PriceListDtos.ResolvedPriceDto;
import com.gnurt.erp.modules.sales.api.dto.PriceListDtos.SavePriceListRequest;
import com.gnurt.erp.modules.sales.application.PriceListService;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * B2B price list endpoints (issue #103, docs/04-api-conventions.md).
 */
@RestController
@RequestMapping("/api/v1/sales/price-lists")
@Tag(name = "Sales - Price Lists")
public class PriceListController {

    private final PriceListService priceListService;

    public PriceListController(PriceListService priceListService) {
        this.priceListService = priceListService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Server-paginated price lists with tier and effective window filters")
    public ApiResponse<PageResponse<PriceListDto>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String tier,
            @RequestParam(required = false) Boolean isActive,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(priceListService.list(search, tier, isActive, pageable));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('sales:order:approve','sales:quotation:write')")
    @Operation(summary = "Create a price list with volume-discount rules (overlap guarded)")
    public ResponseEntity<ApiResponse<PriceListDto>> create(@Valid @RequestBody SavePriceListRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(priceListService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('sales:order:approve','sales:quotation:write')")
    @Operation(summary = "Update a price list and replace its rules")
    public ApiResponse<PriceListDto> update(@PathVariable UUID id,
                                            @Valid @RequestBody SavePriceListRequest request) {
        return ApiResponse.ok(priceListService.update(id, request));
    }

    @GetMapping("/resolve")
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Resolve the effective price for a customer, product and quantity")
    public ApiResponse<ResolvedPriceDto> resolve(
            @RequestParam UUID customerId,
            @RequestParam UUID productId,
            @RequestParam(required = false) BigDecimal qty,
            @RequestParam(required = false) LocalDate asOfDate) {
        return ApiResponse.ok(priceListService.resolve(customerId, productId, qty, asOfDate));
    }
}
