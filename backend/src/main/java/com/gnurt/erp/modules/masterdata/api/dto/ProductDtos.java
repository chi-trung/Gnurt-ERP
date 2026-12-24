package com.gnurt.erp.modules.masterdata.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Product payloads for /api/v1/masterdata/products
 * (docs/design/issue-22-masterdata-partners-api.md).
 *
 * <p>{@code standardCost} is omitted from JSON for callers without {@code inventory:cost:read}.</p>
 */
public final class ProductDtos {

    private ProductDtos() {
    }

    public record ProductResponse(
            UUID id,
            String sku,
            String barcode,
            String name,
            UUID categoryId,
            String categoryName,
            UUID uomId,
            String uomCode,
            UUID defaultTaxId,
            String defaultTaxCode,
            @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal standardCost,
            BigDecimal salePrice,
            BigDecimal minStockLevel,
            String imageUrl,
            boolean isActive,
            long version,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record CreateProductRequest(
            @NotBlank(message = "SKU is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "SKU must be uppercase letters, digits, dash or underscore")
            @Size(max = 64) String sku,
            @Size(max = 64) String barcode,
            @NotBlank(message = "Product name is required") @Size(max = 255) String name,
            @NotNull(message = "Category is required") UUID categoryId,
            @NotNull(message = "UoM is required") UUID uomId,
            UUID defaultTaxId,
            @DecimalMin(value = "0", message = "Standard cost must be >= 0") BigDecimal standardCost,
            @NotNull(message = "Sale price is required")
            @DecimalMin(value = "0", message = "Sale price must be >= 0") BigDecimal salePrice,
            @DecimalMin(value = "0", message = "Minimum stock level must be >= 0") BigDecimal minStockLevel,
            @Size(max = 512) String imageUrl,
            Boolean isActive) {
    }

    public record UpdateProductRequest(
            @Size(max = 64) String barcode,
            @Size(max = 255) String name,
            UUID categoryId,
            UUID uomId,
            UUID defaultTaxId,
            @DecimalMin(value = "0", message = "Standard cost must be >= 0") BigDecimal standardCost,
            @DecimalMin(value = "0", message = "Sale price must be >= 0") BigDecimal salePrice,
            @DecimalMin(value = "0", message = "Minimum stock level must be >= 0") BigDecimal minStockLevel,
            @Size(max = 512) String imageUrl,
            Boolean isActive,
            String reason,
            Long version) {
    }

    public record ImportResult(
            int totalRows,
            int created,
            int updated,
            int skipped,
            List<String> errors) {
    }
}
