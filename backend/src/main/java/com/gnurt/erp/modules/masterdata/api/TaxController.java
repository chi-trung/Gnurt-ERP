package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateTaxRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.TaxResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateTaxRequest;
import com.gnurt.erp.modules.masterdata.application.TaxService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/masterdata/taxes")
@Tag(name = "Master Data - Taxes")
public class TaxController {

    private final TaxService taxService;

    public TaxController(TaxService taxService) {
        this.taxService = taxService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('masterdata:warehouse:manage','masterdata:coa:manage','masterdata:product:read','masterdata:partner:read')")
    @Operation(summary = "List tax rates")
    public ApiResponse<List<TaxResponse>> list() {
        return ApiResponse.ok(taxService.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('masterdata:warehouse:manage')")
    @Operation(summary = "Create a tax rate")
    public ResponseEntity<ApiResponse<TaxResponse>> create(@Valid @RequestBody CreateTaxRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(taxService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:warehouse:manage')")
    @Operation(summary = "Update or soft-deactivate a tax rate (partial update)")
    public ApiResponse<TaxResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateTaxRequest request) {
        return ApiResponse.ok(taxService.update(id, request));
    }
}
