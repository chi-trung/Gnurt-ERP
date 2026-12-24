package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.CreateProductRequest;
import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.ProductResponse;
import com.gnurt.erp.modules.masterdata.api.dto.ProductDtos.UpdateProductRequest;
import com.gnurt.erp.modules.masterdata.application.mapper.ProductMapper;
import com.gnurt.erp.modules.masterdata.domain.Category;
import com.gnurt.erp.modules.masterdata.domain.Product;
import com.gnurt.erp.modules.masterdata.domain.Tax;
import com.gnurt.erp.modules.masterdata.domain.Uom;
import com.gnurt.erp.modules.masterdata.infrastructure.CategoryRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.ProductRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.TaxRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.UomRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Product / SKU management (docs/design/issue-22-masterdata-partners-api.md).
 */
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final UomRepository uomRepository;
    private final TaxRepository taxRepository;
    private final ProductMapper productMapper;
    private final ApplicationEventPublisher events;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository,
                          UomRepository uomRepository,
                          TaxRepository taxRepository,
                          ProductMapper productMapper,
                          ApplicationEventPublisher events) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.uomRepository = uomRepository;
        this.taxRepository = taxRepository;
        this.productMapper = productMapper;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(String search, Boolean isActive, UUID categoryId, Pageable pageable) {
        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("sku")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)));
            }
            if (isActive != null) {
                predicates.add(cb.equal(root.get("active"), isActive));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("categoryId"), categoryId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<Product> page = productRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(UUID id) {
        return toResponse(findProduct(id));
    }

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        String sku = request.sku().trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsBySkuIgnoreCase(sku)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "SKU already exists: " + sku);
        }
        requireCategory(request.categoryId());
        requireUom(request.uomId());
        requireTax(request.defaultTaxId());

        Product product = new Product(sku, request.name().trim(), request.categoryId(), request.uomId());
        product.update(request.barcode(), null, null, null, request.defaultTaxId(),
                money(request.standardCost(), BigDecimal.ZERO), money(request.salePrice(), BigDecimal.ZERO),
                money(request.minStockLevel(), BigDecimal.ZERO), request.imageUrl(), request.isActive());
        Product saved = productRepository.save(product);
        events.publishEvent(AuditLogEvent.of("PRODUCT_CREATE", "PRODUCT", saved.getId(), saved.getSku(),
                null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public ProductResponse update(UUID id, UpdateProductRequest request) {
        Product product = findProduct(id);
        requireVersion(product, request.version());
        if (request.categoryId() != null) {
            requireCategory(request.categoryId());
        }
        if (request.uomId() != null) {
            requireUom(request.uomId());
        }
        requireTax(request.defaultTaxId());

        Map<String, Object> before = snapshot(product);
        product.update(request.barcode(), request.name() == null ? null : request.name().trim(),
                request.categoryId(), request.uomId(), request.defaultTaxId(),
                money(request.standardCost(), null), money(request.salePrice(), null),
                money(request.minStockLevel(), null), request.imageUrl(), request.isActive());
        // Flush so the incremented @Version is returned in the response payload.
        productRepository.saveAndFlush(product);
        events.publishEvent(AuditLogEvent.of("PRODUCT_UPDATE", "PRODUCT", product.getId(), product.getSku(),
                before, snapshot(product)));
        return toResponse(product);
    }

    /** Marks a product inactive instead of deleting it (referenced master data is never deleted). */
    @Transactional
    public ProductResponse deactivate(UUID id) {
        Product product = findProduct(id);
        Map<String, Object> before = snapshot(product);
        product.update(null, null, null, null, null, null, null, null, null, false);
        events.publishEvent(AuditLogEvent.of("PRODUCT_UPDATE", "PRODUCT", product.getId(), product.getSku(),
                before, snapshot(product)));
        return toResponse(product);
    }

    Product findProduct(UUID id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Product not found: " + id));
    }

    void requireVersion(Product product, Long requestedVersion) {
        if (requestedVersion != null && requestedVersion != product.getVersion()) {
            throw new AppException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT,
                    "Product was modified by another user (expected version " + requestedVersion
                            + ", current " + product.getVersion() + ")");
        }
    }

    Category requireCategory(UUID categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Category not found: " + categoryId));
    }

    Uom requireUom(UUID uomId) {
        return uomRepository.findById(uomId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "UoM not found: " + uomId));
    }

    Tax requireTax(UUID taxId) {
        if (taxId == null) {
            return null;
        }
        return taxRepository.findById(taxId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Tax not found: " + taxId));
    }

    /** Money/quantity columns are NUMERIC(19,4): scale 4, HALF_UP. */
    static BigDecimal money(BigDecimal value, BigDecimal fallback) {
        if (value == null) {
            return fallback;
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    /** Builds the DTO; standardCost is null when the caller lacks inventory:cost:read. */
    ProductResponse toResponse(Product product) {
        String categoryName = categoryRepository.findById(product.getCategoryId())
                .map(Category::getName).orElse(null);
        String uomCode = uomRepository.findById(product.getUomId()).map(Uom::getCode).orElse(null);
        String taxCode = product.getDefaultTaxId() == null ? null
                : taxRepository.findById(product.getDefaultTaxId()).map(Tax::getCode).orElse(null);
        BigDecimal visibleCost = CostVisibility.canReadCost() ? product.getStandardCost() : null;
        return productMapper.toResponse(product, categoryName, uomCode, taxCode, visibleCost);
    }

    Map<String, Object> snapshot(Product product) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("sku", product.getSku());
        snapshot.put("name", product.getName());
        snapshot.put("categoryId", product.getCategoryId());
        snapshot.put("uomId", product.getUomId());
        snapshot.put("salePrice", product.getSalePrice().toPlainString());
        snapshot.put("minStockLevel", product.getMinStockLevel().toPlainString());
        snapshot.put("isActive", product.isActive());
        return snapshot;
    }
}
