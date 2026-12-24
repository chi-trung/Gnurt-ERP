package com.gnurt.erp.modules.purchasing.api;

import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.ConvertRequisitionRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PurchaseOrderResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.ReasonRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.RequisitionResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.SaveRequisitionRequest;
import com.gnurt.erp.modules.purchasing.application.PurchaseRequisitionService;
import com.gnurt.erp.modules.purchasing.domain.PrStatus;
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
@RequestMapping("/api/v1/purchasing/requisitions")
@Tag(name = "Purchasing - Purchase Requisitions")
public class PurchaseRequisitionController {

    private final PurchaseRequisitionService requisitionService;

    public PurchaseRequisitionController(PurchaseRequisitionService requisitionService) {
        this.requisitionService = requisitionService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('purchasing:pr:read')")
    @Operation(summary = "Server-paginated purchase requisitions")
    public ApiResponse<PageResponse<RequisitionResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) PrStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(requisitionService.list(search, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('purchasing:pr:read')")
    @Operation(summary = "Get a purchase requisition with its lines")
    public ApiResponse<RequisitionResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(requisitionService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('purchasing:pr:write')")
    @Operation(summary = "Create a DRAFT purchase requisition")
    public ResponseEntity<ApiResponse<RequisitionResponse>> create(
            @Valid @RequestBody SaveRequisitionRequest request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                requisitionService.create(request, actorId(authentication), branchId(authentication)),
                "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('purchasing:pr:write')")
    @Operation(summary = "Update a DRAFT/REJECTED requisition")
    public ApiResponse<RequisitionResponse> update(@PathVariable UUID id,
                                                   @Valid @RequestBody SaveRequisitionRequest request) {
        return ApiResponse.ok(requisitionService.update(id, request));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('purchasing:pr:write')")
    @Operation(summary = "Submit the requisition for approval")
    public ApiResponse<RequisitionResponse> submit(@PathVariable UUID id) {
        return ApiResponse.ok(requisitionService.submit(id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('purchasing:pr:approve')")
    @Operation(summary = "Approve the requisition")
    public ApiResponse<RequisitionResponse> approve(@PathVariable UUID id, Authentication authentication) {
        return ApiResponse.ok(requisitionService.approve(id, actorId(authentication)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('purchasing:pr:approve')")
    @Operation(summary = "Reject the requisition (reason required)")
    public ApiResponse<RequisitionResponse> reject(@PathVariable UUID id,
                                                   @Valid @RequestBody ReasonRequest request,
                                                   Authentication authentication) {
        return ApiResponse.ok(requisitionService.reject(id, actorId(authentication), request.reason()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('purchasing:pr:write')")
    @Operation(summary = "Cancel a DRAFT/PENDING requisition")
    public ApiResponse<RequisitionResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(requisitionService.cancel(id));
    }

    @PostMapping("/{id}/convert-to-po")
    @PreAuthorize("hasAuthority('purchasing:pr:write')")
    @Operation(summary = "Convert an APPROVED requisition into a DRAFT purchase order")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> convertToPo(
            @PathVariable UUID id, @Valid @RequestBody ConvertRequisitionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(requisitionService.convertToPo(id, request), "Purchase order created"));
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }

    private UUID branchId(Authentication authentication) {
        if (authentication instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken jwt) {
            String branch = jwt.getToken().getClaimAsString("branchId");
            return branch == null ? null : UUID.fromString(branch);
        }
        return null;
    }
}
