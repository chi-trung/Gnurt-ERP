package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateWarehouseRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateWarehouseRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.WarehouseResponse;
import com.gnurt.erp.modules.masterdata.application.WarehouseService;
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
@RequestMapping("/api/v1/masterdata/warehouses")
@Tag(name = "Master Data - Warehouses")
public class WarehouseController {

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('masterdata:warehouse:manage','masterdata:coa:manage','masterdata:product:read','masterdata:partner:read')")
    @Operation(summary = "List warehouses with branch code and name")
    public ApiResponse<List<WarehouseResponse>> list() {
        return ApiResponse.ok(warehouseService.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('masterdata:warehouse:manage')")
    @Operation(summary = "Create a warehouse")
    public ResponseEntity<ApiResponse<WarehouseResponse>> create(@Valid @RequestBody CreateWarehouseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(warehouseService.create(request), "Created"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('masterdata:warehouse:manage')")
    @Operation(summary = "Update or soft-deactivate a warehouse (partial update)")
    public ApiResponse<WarehouseResponse> update(@PathVariable UUID id,
                                                 @Valid @RequestBody UpdateWarehouseRequest request) {
        return ApiResponse.ok(warehouseService.update(id, request));
    }
}
