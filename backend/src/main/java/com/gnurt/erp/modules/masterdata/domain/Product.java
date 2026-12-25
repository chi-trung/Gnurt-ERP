package com.gnurt.erp.modules.masterdata.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Product / SKU master record (docs/03-database-erd.md V2 — products).
 * {@code standardCost} is a restricted field (inventory:cost:read) enforced at the API layer.
 */
@Entity
@Table(name = "products")
public class Product extends AuditableEntity {

    @Column(name = "sku", nullable = false, unique = true, length = 64)
    private String sku;

    @Column(name = "barcode", length = 64)
    private String barcode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Column(name = "uom_id", nullable = false)
    private UUID uomId;

    @Column(name = "default_tax_id")
    private UUID defaultTaxId;

    @Column(name = "standard_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal standardCost = BigDecimal.ZERO;

    @Column(name = "sale_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal salePrice = BigDecimal.ZERO;

    @Column(name = "min_stock_level", nullable = false, precision = 19, scale = 4)
    private BigDecimal minStockLevel = BigDecimal.ZERO;

    @Column(name = "max_stock_level", precision = 19, scale = 4)
    private BigDecimal maxStockLevel;

    @Column(name = "preferred_supplier_id")
    private UUID preferredSupplierId;

    @Column(name = "image_url", length = 512)
    private String imageUrl;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Product() {
        // JPA
    }

    public Product(String sku, String name, UUID categoryId, UUID uomId) {
        this.sku = sku;
        this.name = name;
        this.categoryId = categoryId;
        this.uomId = uomId;
        this.active = true;
    }

    public String getSku() {
        return sku;
    }

    public String getBarcode() {
        return barcode;
    }

    public String getName() {
        return name;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public UUID getUomId() {
        return uomId;
    }

    public UUID getDefaultTaxId() {
        return defaultTaxId;
    }

    public BigDecimal getStandardCost() {
        return standardCost;
    }

    public BigDecimal getSalePrice() {
        return salePrice;
    }

    public BigDecimal getMinStockLevel() {
        return minStockLevel;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public boolean isActive() {
        return active;
    }

    public long getVersion() {
        return version;
    }

    /** Partial update: null arguments keep the stored value. */
    public void update(String barcode, String name, UUID categoryId, UUID uomId, UUID defaultTaxId,
                       BigDecimal standardCost, BigDecimal salePrice, BigDecimal minStockLevel,
                       String imageUrl, Boolean active) {
        if (barcode != null) {
            this.barcode = barcode;
        }
        if (name != null) {
            this.name = name;
        }
        if (categoryId != null) {
            this.categoryId = categoryId;
        }
        if (uomId != null) {
            this.uomId = uomId;
        }
        if (defaultTaxId != null) {
            this.defaultTaxId = defaultTaxId;
        }
        if (standardCost != null) {
            this.standardCost = standardCost;
        }
        if (salePrice != null) {
            this.salePrice = salePrice;
        }
        if (minStockLevel != null) {
            this.minStockLevel = minStockLevel;
        }
        if (imageUrl != null) {
            this.imageUrl = imageUrl;
        }
        if (active != null) {
            this.active = active;
        }
    }
}
