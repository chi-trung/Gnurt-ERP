package com.gnurt.erp.modules.purchasing.api;

import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.BillResponse;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.PostBillRequest;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.SaveBillRequest;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.ThreeWayMatchResponse;
import com.gnurt.erp.modules.purchasing.application.SupplierBillService;
import com.gnurt.erp.modules.purchasing.application.ThreeWayMatchService;
import org.springframework.security.core.Authentication;
import com.gnurt.erp.modules.purchasing.domain.BillStatus;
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
@RequestMapping("/api/v1/purchasing/bills")
@Tag(name = "Purchasing - Supplier Bills")
public class SupplierBillController {

    private final SupplierBillService billService;
    private final ThreeWayMatchService threeWayMatchService;

    public SupplierBillController(SupplierBillService billService,
                                  ThreeWayMatchService threeWayMatchService) {
        this.billService = billService;
        this.threeWayMatchService = threeWayMatchService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('purchasing:po:read','purchasing:bill:write','purchasing:bill:post')")
    @Operation(summary = "Server-paginated supplier bills")
    public ApiResponse<PageResponse<BillResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) BillStatus status,
            @RequestParam(required = false) UUID supplierId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(billService.list(search, status, supplierId, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('purchasing:po:read','purchasing:bill:write','purchasing:bill:post')")
    @Operation(summary = "Get a supplier bill with its lines and totals")
    public ApiResponse<BillResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(billService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('purchasing:bill:write')")
    @Operation(summary = "Create a DRAFT supplier bill")
    public ResponseEntity<ApiResponse<BillResponse>> create(@Valid @RequestBody SaveBillRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(billService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('purchasing:bill:write')")
    @Operation(summary = "Update a DRAFT supplier bill (recalculates subtotal, VAT and total)")
    public ApiResponse<BillResponse> update(@PathVariable UUID id, @Valid @RequestBody SaveBillRequest request) {
        return ApiResponse.ok(billService.update(id, request));
    }

    @GetMapping("/{id}/three-way-match")
    @PreAuthorize("hasAnyAuthority('purchasing:po:read','purchasing:bill:write','purchasing:bill:post','purchasing:bill:read')")
    @Operation(summary = "Inspect the 3-way match (PO vs GRN vs Bill) for a supplier bill")
    public ApiResponse<ThreeWayMatchResponse> threeWayMatch(@PathVariable UUID id) {
        return ApiResponse.ok(threeWayMatchService.evaluate(id));
    }

    @PostMapping("/{id}/post")
    @PreAuthorize("hasAuthority('purchasing:bill:post')")
    @Operation(summary = "Post the bill after 3-way matching (optional overrideMismatch + overrideReason require purchasing:bill:override)")
    public ApiResponse<BillResponse> post(@PathVariable UUID id,
                                          @RequestBody(required = false) PostBillRequest request,
                                          Authentication authentication) {
        UUID actorId = null;
        boolean canOverride = false;
        if (authentication != null) {
            try {
                actorId = UUID.fromString(authentication.getName());
            } catch (IllegalArgumentException ignored) {
                actorId = null;
            }
            canOverride = authentication.getAuthorities().stream()
                    .anyMatch(a -> "purchasing:bill:override".equals(a.getAuthority()));
        }
        return ApiResponse.ok(billService.post(id, request, actorId, canOverride));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('purchasing:bill:write')")
    @Operation(summary = "Cancel a DRAFT supplier bill")
    public ApiResponse<BillResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(billService.cancel(id));
    }
}
