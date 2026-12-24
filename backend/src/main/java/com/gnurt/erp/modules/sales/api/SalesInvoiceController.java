package com.gnurt.erp.modules.sales.api;

import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SalesInvoiceResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SaveInvoiceRequest;
import com.gnurt.erp.modules.sales.application.SalesInvoiceService;
import com.gnurt.erp.modules.sales.domain.SalesInvoiceStatus;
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
@RequestMapping("/api/v1/sales/invoices")
@Tag(name = "Sales - Sales Invoices")
public class SalesInvoiceController {

    private final SalesInvoiceService invoiceService;

    public SalesInvoiceController(SalesInvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Server-paginated sales invoices")
    public ApiResponse<PageResponse<SalesInvoiceResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) SalesInvoiceStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(invoiceService.list(search, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Get a sales invoice with its lines")
    public ApiResponse<SalesInvoiceResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(invoiceService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('sales:invoice:write')")
    @Operation(summary = "Create a DRAFT sales invoice")
    public ResponseEntity<ApiResponse<SalesInvoiceResponse>> create(@Valid @RequestBody SaveInvoiceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(invoiceService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('sales:invoice:write')")
    @Operation(summary = "Update a DRAFT sales invoice")
    public ApiResponse<SalesInvoiceResponse> update(@PathVariable UUID id,
                                                    @Valid @RequestBody SaveInvoiceRequest request) {
        return ApiResponse.ok(invoiceService.update(id, request));
    }

    @PostMapping("/{id}/post")
    @PreAuthorize("hasAuthority('sales:invoice:post')")
    @Operation(summary = "Post the invoice: DR 1100 AR / CR 4010 Revenue + CR 2110 Output VAT")
    public ApiResponse<SalesInvoiceResponse> post(@PathVariable UUID id) {
        return ApiResponse.ok(invoiceService.post(id));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('sales:invoice:write')")
    @Operation(summary = "Cancel a DRAFT sales invoice")
    public ApiResponse<SalesInvoiceResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(invoiceService.cancel(id));
    }
}
