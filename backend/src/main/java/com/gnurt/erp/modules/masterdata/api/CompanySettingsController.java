package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CompanySettingsResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateCompanySettingsRequest;
import com.gnurt.erp.modules.masterdata.application.CompanySettingsService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/masterdata/company-settings")
@Tag(name = "Master Data - Company Settings")
public class CompanySettingsController {

    private final CompanySettingsService companySettingsService;

    public CompanySettingsController(CompanySettingsService companySettingsService) {
        this.companySettingsService = companySettingsService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Company profile and base currency")
    public ApiResponse<CompanySettingsResponse> get() {
        return ApiResponse.ok(companySettingsService.get());
    }

    @PutMapping
    @PreAuthorize("hasAnyAuthority('masterdata:coa:manage','masterdata:warehouse:manage')")
    @Operation(summary = "Update company profile (partial update)")
    public ApiResponse<CompanySettingsResponse> update(@Valid @RequestBody UpdateCompanySettingsRequest request) {
        return ApiResponse.ok(companySettingsService.update(request));
    }
}
