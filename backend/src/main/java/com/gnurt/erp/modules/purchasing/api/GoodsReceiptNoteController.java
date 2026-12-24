package com.gnurt.erp.modules.purchasing.api;

import com.gnurt.erp.modules.purchasing.api.dto.GrnDtos.GrnResponse;
import com.gnurt.erp.modules.purchasing.api.dto.GrnDtos.SaveGrnRequest;
import com.gnurt.erp.modules.purchasing.application.GoodsReceiptNoteService;
import com.gnurt.erp.modules.purchasing.domain.GrnStatus;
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
@RequestMapping("/api/v1/inventory/grns")
@Tag(name = "Purchasing - Goods Receipt Notes")
public class GoodsReceiptNoteController {

    private final GoodsReceiptNoteService grnService;

    public GoodsReceiptNoteController(GoodsReceiptNoteService grnService) {
        this.grnService = grnService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('inventory:stock:read')")
    @Operation(summary = "Server-paginated goods receipt notes")
    public ApiResponse<PageResponse<GrnResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) GrnStatus status,
            @RequestParam(required = false) UUID poId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(grnService.list(search, status, poId, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:stock:read')")
    @Operation(summary = "Get a goods receipt note with its lines")
    public ApiResponse<GrnResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(grnService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('inventory:grn:write')")
    @Operation(summary = "Create a DRAFT goods receipt note against an approved PO")
    public ResponseEntity<ApiResponse<GrnResponse>> create(@Valid @RequestBody SaveGrnRequest request,
                                                           Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(grnService.create(request, actorId(authentication)), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('inventory:grn:write')")
    @Operation(summary = "Update a DRAFT goods receipt note")
    public ApiResponse<GrnResponse> update(@PathVariable UUID id, @Valid @RequestBody SaveGrnRequest request) {
        return ApiResponse.ok(grnService.update(id, request));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('inventory:grn:confirm')")
    @Operation(summary = "Confirm receipt: increases stock at PO cost, updates PO and posts DR 1200 / CR 2020")
    public ApiResponse<GrnResponse> confirm(@PathVariable UUID id, Authentication authentication) {
        return ApiResponse.ok(grnService.confirm(id, actorId(authentication)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('inventory:grn:write')")
    @Operation(summary = "Cancel a DRAFT goods receipt note")
    public ApiResponse<GrnResponse> cancel(@PathVariable UUID id) {
        return ApiResponse.ok(grnService.cancel(id));
    }

    private UUID actorId(Authentication authentication) {
        return authentication == null ? null : UUID.fromString(authentication.getName());
    }
}
