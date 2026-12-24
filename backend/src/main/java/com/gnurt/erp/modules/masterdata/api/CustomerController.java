package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.ArSummaryResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CreateCustomerRequest;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CustomerResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.UpdateCustomerRequest;
import com.gnurt.erp.modules.masterdata.application.PartnerService;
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
@RequestMapping("/api/v1/masterdata/customers")
@Tag(name = "Master Data - Customers")
public class CustomerController {

    private final PartnerService partnerService;

    public CustomerController(PartnerService partnerService) {
        this.partnerService = partnerService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('masterdata:partner:read')")
    @Operation(summary = "Server-paginated customer list")
    public ApiResponse<PageResponse<CustomerResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean isActive,
            @PageableDefault(size = 20, sort = "code", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.ok(partnerService.listCustomers(search, isActive, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:partner:read')")
    @Operation(summary = "Get a single customer")
    public ApiResponse<CustomerResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(partnerService.getCustomer(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('masterdata:partner:write')")
    @Operation(summary = "Create a customer with credit limit and payment terms")
    public ResponseEntity<ApiResponse<CustomerResponse>> create(
            @Valid @RequestBody CreateCustomerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(partnerService.createCustomer(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:partner:write')")
    @Operation(summary = "Update or soft-deactivate a customer (partial update)")
    public ApiResponse<CustomerResponse> update(@PathVariable UUID id,
                                                @Valid @RequestBody UpdateCustomerRequest request) {
        return ApiResponse.ok(partnerService.updateCustomer(id, request));
    }

    @GetMapping("/{id}/ar-summary")
    @PreAuthorize("hasAuthority('masterdata:partner:read')")
    @Operation(summary = "Accounts receivable summary for the partner detail view")
    public ApiResponse<ArSummaryResponse> arSummary(@PathVariable UUID id) {
        return ApiResponse.ok(partnerService.customerArSummary(id));
    }
}
