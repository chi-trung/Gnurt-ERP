package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.ApSummaryResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CreateSupplierRequest;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.SupplierResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.UpdateSupplierRequest;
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
@RequestMapping("/api/v1/masterdata/suppliers")
@Tag(name = "Master Data - Suppliers")
public class SupplierController {

    private final PartnerService partnerService;

    public SupplierController(PartnerService partnerService) {
        this.partnerService = partnerService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('masterdata:partner:read')")
    @Operation(summary = "Server-paginated supplier list")
    public ApiResponse<PageResponse<SupplierResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean isActive,
            @PageableDefault(size = 20, sort = "code", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.ok(partnerService.listSuppliers(search, isActive, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:partner:read')")
    @Operation(summary = "Get a single supplier")
    public ApiResponse<SupplierResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(partnerService.getSupplier(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('masterdata:partner:write')")
    @Operation(summary = "Create a supplier")
    public ResponseEntity<ApiResponse<SupplierResponse>> create(
            @Valid @RequestBody CreateSupplierRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(partnerService.createSupplier(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:partner:write')")
    @Operation(summary = "Update or soft-deactivate a supplier (partial update)")
    public ApiResponse<SupplierResponse> update(@PathVariable UUID id,
                                                @Valid @RequestBody UpdateSupplierRequest request) {
        return ApiResponse.ok(partnerService.updateSupplier(id, request));
    }

    @GetMapping("/{id}/ap-summary")
    @PreAuthorize("hasAuthority('masterdata:partner:read')")
    @Operation(summary = "Accounts payable summary for the partner detail view")
    public ApiResponse<ApSummaryResponse> apSummary(@PathVariable UUID id) {
        return ApiResponse.ok(partnerService.supplierApSummary(id));
    }
}
