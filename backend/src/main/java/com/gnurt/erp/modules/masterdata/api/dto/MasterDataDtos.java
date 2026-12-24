package com.gnurt.erp.modules.masterdata.api.dto;

import com.gnurt.erp.modules.masterdata.domain.AccountType;
import com.gnurt.erp.modules.masterdata.domain.NormalBalance;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Request / response payloads for the master data core APIs
 * (docs/design/issue-5-masterdata-core-api.md).
 *
 * <p>Update payloads are partial: null fields keep the stored value, which lets the UI
 * PATCH-style toggle {@code isActive} with a small body.</p>
 */
public final class MasterDataDtos {

    private MasterDataDtos() {
    }

    // ---------------------------------------------------------------- company settings

    public record CompanySettingsResponse(
            UUID id,
            String companyName,
            String taxCode,
            String baseCurrency,
            String address,
            String email,
            String phone,
            String logoUrl) {
    }

    public record UpdateCompanySettingsRequest(
            @Size(max = 255) String companyName,
            @Size(max = 64) String taxCode,
            @Size(max = 8) String baseCurrency,
            @Size(max = 255) String address,
            @Email(message = "Email must be a valid address") String email,
            @Size(max = 64) String phone,
            @Size(max = 512) String logoUrl) {
    }

    // ---------------------------------------------------------------- warehouses

    public record WarehouseResponse(
            UUID id,
            UUID branchId,
            String branchCode,
            String branchName,
            String code,
            String name,
            String address,
            boolean isActive) {
    }

    public record CreateWarehouseRequest(
            @NotNull(message = "Branch is required") UUID branchId,
            @NotBlank(message = "Warehouse code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Warehouse code must be uppercase letters, digits, dash or underscore")
            @Size(max = 32) String code,
            @NotBlank(message = "Warehouse name is required") @Size(max = 128) String name,
            @Size(max = 255) String address,
            Boolean isActive) {
    }

    public record UpdateWarehouseRequest(
            UUID branchId,
            @Size(max = 128) String name,
            @Size(max = 255) String address,
            Boolean isActive,
            String reason) {
    }

    // ---------------------------------------------------------------- categories

    public record CategoryResponse(
            UUID id,
            UUID parentId,
            String code,
            String name,
            boolean isActive) {
    }

    public record CreateCategoryRequest(
            UUID parentId,
            @NotBlank(message = "Category code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Category code must be uppercase letters, digits, dash or underscore")
            @Size(max = 32) String code,
            @NotBlank(message = "Category name is required") @Size(max = 128) String name,
            Boolean isActive) {
    }

    public record UpdateCategoryRequest(
            UUID parentId,
            @Size(max = 128) String name,
            Boolean isActive,
            String reason) {
    }

    // ---------------------------------------------------------------- uoms

    public record UomResponse(
            UUID id,
            String code,
            String name,
            boolean isActive) {
    }

    public record CreateUomRequest(
            @NotBlank(message = "UoM code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "UoM code must be uppercase letters, digits, dash or underscore")
            @Size(max = 32) String code,
            @NotBlank(message = "UoM name is required") @Size(max = 128) String name,
            Boolean isActive) {
    }

    public record UpdateUomRequest(
            @Size(max = 128) String name,
            Boolean isActive,
            String reason) {
    }

    // ---------------------------------------------------------------- taxes

    public record TaxResponse(
            UUID id,
            String code,
            String name,
            BigDecimal rate,
            boolean isDefault,
            boolean isActive) {
    }

    public record CreateTaxRequest(
            @NotBlank(message = "Tax code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Tax code must be uppercase letters, digits, dash or underscore")
            @Size(max = 32) String code,
            @NotBlank(message = "Tax name is required") @Size(max = 128) String name,
            @NotNull(message = "Tax rate is required")
            @DecimalMin(value = "0", message = "Tax rate must be >= 0")
            @DecimalMax(value = "100", message = "Tax rate must be <= 100") BigDecimal rate,
            Boolean isDefault,
            Boolean isActive) {
    }

    public record UpdateTaxRequest(
            @Size(max = 128) String name,
            @DecimalMin(value = "0", message = "Tax rate must be >= 0")
            @DecimalMax(value = "100", message = "Tax rate must be <= 100") BigDecimal rate,
            Boolean isDefault,
            Boolean isActive,
            String reason) {
    }

    // ---------------------------------------------------------------- chart of accounts

    public record AccountResponse(
            UUID id,
            String code,
            String name,
            AccountType accountType,
            NormalBalance normalBalance,
            UUID parentId,
            boolean isPostable,
            boolean isActive) {
    }

    public record CreateAccountRequest(
            @NotBlank(message = "Account code is required") @Size(max = 32) String code,
            @NotBlank(message = "Account name is required") @Size(max = 128) String name,
            @NotNull(message = "Account type is required") AccountType accountType,
            @NotNull(message = "Normal balance is required") NormalBalance normalBalance,
            UUID parentId,
            Boolean isPostable,
            Boolean isActive) {
    }

    public record UpdateAccountRequest(
            @Size(max = 128) String name,
            AccountType accountType,
            NormalBalance normalBalance,
            UUID parentId,
            Boolean isPostable,
            Boolean isActive,
            String reason) {
    }
}
