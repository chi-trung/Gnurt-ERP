package com.gnurt.erp.modules.sales.api;

import com.gnurt.erp.modules.sales.api.dto.SalesDtos.ConvertQuotationRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.QuotationResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SalesOrderResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SaveQuotationRequest;
import com.gnurt.erp.modules.sales.application.QuotationService;
import com.gnurt.erp.modules.sales.domain.QuotationStatus;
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
@RequestMapping("/api/v1/sales/quotations")
@Tag(name = "Sales - Quotations")
public class QuotationController {

    private final QuotationService quotationService;

    public QuotationController(QuotationService quotationService) {
        this.quotationService = quotationService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('sales:quotation:write','sales:order:read')")
    @Operation(summary = "Server-paginated quotations")
    public ApiResponse<PageResponse<QuotationResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) QuotationStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(quotationService.list(search, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('sales:quotation:write','sales:order:read')")
    @Operation(summary = "Get a quotation with its lines")
    public ApiResponse<QuotationResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(quotationService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('sales:quotation:write')")
    @Operation(summary = "Create a DRAFT quotation")
    public ResponseEntity<ApiResponse<QuotationResponse>> create(@Valid @RequestBody SaveQuotationRequest request,
                                                                 Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(quotationService.create(request, actorId(authentication)), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('sales:quotation:write')")
    @Operation(summary = "Update a DRAFT quotation")
    public ApiResponse<QuotationResponse> update(@PathVariable UUID id,
                                                 @Valid @RequestBody SaveQuotationRequest request) {
        return ApiResponse.ok(quotationService.update(id, request));
    }

    @PostMapping("/{id}/send")
    @PreAuthorize("hasAuthority('sales:quotation:write')")
    @Operation(summary = "Send the quotation to the customer")
    public ApiResponse<QuotationResponse> send(@PathVariable UUID id) {
        return ApiResponse.ok(quotationService.send(id));
    }

    @PostMapping("/{id}/accept")
    @PreAuthorize("hasAuthority('sales:quotation:write')")
    @Operation(summary = "Mark a SENT quotation as accepted")
    public ApiResponse<QuotationResponse> accept(@PathVariable UUID id) {
        return ApiResponse.ok(quotationService.accept(id));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('sales:quotation:write')")
    @Operation(summary = "Mark a SENT quotation as rejected")
    public ApiResponse<QuotationResponse> reject(@PathVariable UUID id) {
        return ApiResponse.ok(quotationService.reject(id));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('sales:quotation:write')")
    @Operation(summary = "Cancel a DRAFT/SENT quotation")
    public ApiResponse<QuotationResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(quotationService.cancel(id));
    }

    @PostMapping("/{id}/convert-to-so")
    @PreAuthorize("hasAuthority('sales:quotation:write')")
    @Operation(summary = "Convert an ACCEPTED quotation into a DRAFT sales order")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> convertToSo(
            @PathVariable UUID id, @Valid @RequestBody ConvertQuotationRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                quotationService.convertToSo(id, request, actorId(authentication)), "Sales order created"));
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }
}
