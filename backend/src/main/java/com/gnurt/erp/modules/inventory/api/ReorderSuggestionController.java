package com.gnurt.erp.modules.inventory.api;

import com.gnurt.erp.modules.inventory.api.dto.ReorderDtos.DismissReorderRequest;
import com.gnurt.erp.modules.inventory.api.dto.ReorderDtos.GenerateDraftPrRequest;
import com.gnurt.erp.modules.inventory.api.dto.ReorderDtos.GenerateDraftPrResponse;
import com.gnurt.erp.modules.inventory.api.dto.ReorderDtos.ReorderSuggestionDto;
import com.gnurt.erp.modules.inventory.api.dto.ReorderDtos.ScanReorderResultDto;
import com.gnurt.erp.modules.inventory.application.ReorderSuggestionService;
import com.gnurt.erp.shared.web.ApiResponse;
import com.gnurt.erp.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Auto-reorder scanner & draft PR suggestion endpoints (issue #104,
 * docs/04-api-conventions.md).
 */
@RestController
@RequestMapping("/api/v1/inventory/reorder-suggestions")
@Tag(name = "Inventory - Auto-Reorder Suggestions")
public class ReorderSuggestionController {

    private final ReorderSuggestionService suggestionService;

    public ReorderSuggestionController(ReorderSuggestionService suggestionService) {
        this.suggestionService = suggestionService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('inventory:stock:read','purchasing:pr:write')")
    @Operation(summary = "Server-paginated reorder suggestions (filter by status, warehouse and product search)")
    public ApiResponse<PageResponse<ReorderSuggestionDto>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(suggestionService.list(status, warehouseId, search, pageable));
    }

    @PostMapping("/scan")
    @PreAuthorize("hasAnyAuthority('inventory:stock:read','purchasing:pr:write')")
    @Operation(summary = "Scan stock balances against min/max levels and refresh OPEN suggestions idempotently")
    public ApiResponse<ScanReorderResultDto> scan() {
        return ApiResponse.ok(suggestionService.scan());
    }

    @PostMapping("/generate-pr")
    @PreAuthorize("hasAuthority('purchasing:pr:write')")
    @Operation(summary = "Create Draft PRs grouped by branch for the selected suggestions and mark them CONVERTED")
    public ApiResponse<GenerateDraftPrResponse> generateDraftPr(
            @Valid @RequestBody GenerateDraftPrRequest request) {
        return ApiResponse.ok(suggestionService.generateDraftPr(request.suggestionIds()));
    }

    @PostMapping("/{id}/dismiss")
    @PreAuthorize("hasAuthority('purchasing:pr:write')")
    @Operation(summary = "Dismiss an OPEN reorder suggestion")
    public ApiResponse<ReorderSuggestionDto> dismiss(@PathVariable UUID id,
                                                     @RequestBody(required = false) DismissReorderRequest request) {
        return ApiResponse.ok(suggestionService.dismiss(id, request == null ? null : request.reason()));
    }
}
