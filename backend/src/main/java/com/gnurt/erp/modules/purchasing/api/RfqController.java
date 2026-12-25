package com.gnurt.erp.modules.purchasing.api;

import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.AwardRfqRequest;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.AwardRfqResponse;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.CreateRfqRequest;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqBidDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqComparisonDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.SubmitRfqBidRequest;
import com.gnurt.erp.modules.purchasing.application.RfqService;
import com.gnurt.erp.modules.purchasing.domain.RfqStatus;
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

import java.util.UUID;

/**
 * RFQ & supplier bid comparison endpoints (issue #102, docs/04-api-conventions.md).
 */
@RestController
@RequestMapping("/api/v1/purchasing/rfqs")
@Tag(name = "Purchasing - RFQ & Bid Comparison")
public class RfqController {

    private final RfqService rfqService;

    public RfqController(RfqService rfqService) {
        this.rfqService = rfqService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('purchasing:po:read')")
    @Operation(summary = "Server-paginated RFQs with bid and line counts")
    public ApiResponse<PageResponse<RfqDto>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RfqStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ApiResponse.ok(rfqService.list(search, status, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('purchasing:po:read')")
    @Operation(summary = "Get an RFQ with its lines and supplier bids")
    public ApiResponse<RfqDto> get(@PathVariable UUID id) {
        return ApiResponse.ok(rfqService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('purchasing:po:write')")
    @Operation(summary = "Create a DRAFT RFQ (optionally seeded from an approved PR)")
    public ResponseEntity<ApiResponse<RfqDto>> create(@Valid @RequestBody CreateRfqRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(rfqService.create(request), "Created"));
    }

    @PostMapping("/{id}/bids")
    @PreAuthorize("hasAuthority('purchasing:po:write')")
    @Operation(summary = "Add or update a supplier bid on the RFQ (opens the RFQ on the first bid)")
    public ResponseEntity<ApiResponse<RfqBidDto>> submitBid(@PathVariable UUID id,
                                                           @Valid @RequestBody SubmitRfqBidRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(rfqService.submitBid(id, request), "Created"));
    }

    @GetMapping("/{id}/comparison")
    @PreAuthorize("hasAuthority('purchasing:po:read')")
    @Operation(summary = "Side-by-side bid comparison matrix (lowest unit price, shortest lead time, weighted score)")
    public ApiResponse<RfqComparisonDto> comparison(@PathVariable UUID id) {
        return ApiResponse.ok(rfqService.comparison(id));
    }

    @PostMapping("/{id}/award")
    @PreAuthorize("hasAnyAuthority('purchasing:po:approve','purchasing:po:write')")
    @Operation(summary = "Award the winning bid and atomically create a Draft Purchase Order")
    public ApiResponse<AwardRfqResponse> award(@PathVariable UUID id, @Valid @RequestBody AwardRfqRequest request) {
        return ApiResponse.ok(rfqService.award(id, request));
    }
}
