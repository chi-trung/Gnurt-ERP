package com.gnurt.erp.modules.sales.application;

import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.sales.api.dto.PriceListDtos.PriceListDto;
import com.gnurt.erp.modules.sales.api.dto.PriceListDtos.PriceListRuleDto;
import com.gnurt.erp.modules.sales.api.dto.PriceListDtos.PriceListRuleRequest;
import com.gnurt.erp.modules.sales.api.dto.PriceListDtos.ResolvedPriceDto;
import com.gnurt.erp.modules.sales.api.dto.PriceListDtos.SavePriceListRequest;
import com.gnurt.erp.modules.sales.domain.PriceList;
import com.gnurt.erp.modules.sales.domain.PriceListRule;
import com.gnurt.erp.modules.sales.infrastructure.PriceListRepository;
import com.gnurt.erp.modules.sales.infrastructure.PriceListRuleRepository;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * B2B price lists & volume discounts (issue #103, docs/design/issue-103-b2b-price-lists.md).
 */
@Service
public class PriceListService {

    private static final Set<String> TIERS = Set.of("RETAIL", "WHOLESALE", "VIP");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final PriceListRepository priceListRepository;
    private final PriceListRuleRepository ruleRepository;
    private final MasterDataFacade masterDataFacade;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher events;

    public PriceListService(PriceListRepository priceListRepository,
                            PriceListRuleRepository ruleRepository,
                            MasterDataFacade masterDataFacade,
                            org.springframework.jdbc.core.JdbcTemplate jdbcTemplate,
                            ApplicationEventPublisher events) {
        this.priceListRepository = priceListRepository;
        this.ruleRepository = ruleRepository;
        this.masterDataFacade = masterDataFacade;
        this.jdbcTemplate = jdbcTemplate;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<PriceListDto> list(String search, String tier, Boolean isActive, Pageable pageable) {
        Specification<PriceList> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)));
            }
            if (tier != null && !tier.isBlank()) {
                predicates.add(cb.equal(root.get("tier"), normalizeTier(tier)));
            }
            if (isActive != null) {
                predicates.add(cb.equal(root.get("active"), isActive));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<PriceList> page = priceListRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toDto);
    }

    @Transactional
    public PriceListDto create(SavePriceListRequest request) {
        String tier = validate(request);
        if (priceListRepository.existsByCode(request.code())) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                    "A price list with code " + request.code() + " already exists");
        }
        PriceList priceList = new PriceList(request.code(), request.name().trim(), tier,
                request.currency(), request.effectiveFrom(), request.effectiveTo(),
                request.isActive() == null || request.isActive());
        List<PriceListRule> rules = buildRules(request.rules());
        checkOverlapGuard(tier, request.effectiveFrom(), request.effectiveTo(), rules, UUID.randomUUID());
        priceList.replaceRules(rules);
        PriceList saved = priceListRepository.saveAndFlush(priceList);
        events.publishEvent(AuditLogEvent.of("PRICE_LIST_CREATE", "PRICE_LIST", saved.getId(),
                saved.getCode(), null, Map.of("tier", saved.getTier(),
                        "rules", String.valueOf(saved.getRules().size()))));
        return toDto(saved);
    }

    @Transactional
    public PriceListDto update(UUID id, SavePriceListRequest request) {
        String tier = validate(request);
        PriceList priceList = priceListRepository.findWithRulesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Price list not found: " + id));
        if (request.version() != null && request.version() != priceList.getVersion()) {
            throw new AppException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT,
                    "Price list was modified by another user (expected version " + request.version()
                            + ", current " + priceList.getVersion() + ")");
        }
        if (!priceList.getCode().equals(request.code()) && priceListRepository.existsByCode(request.code())) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                    "A price list with code " + request.code() + " already exists");
        }
        List<PriceListRule> rules = buildRules(request.rules());
        boolean active = request.isActive() == null || request.isActive();
        if (active) {
            checkOverlapGuard(tier, request.effectiveFrom(), request.effectiveTo(), rules, priceList.getId());
        }
        priceList.update(request.code(), request.name().trim(), tier, request.currency(),
                request.effectiveFrom(), request.effectiveTo(), active);
        priceList.replaceRules(List.of());
        priceListRepository.saveAndFlush(priceList);
        priceList.replaceRules(rules);
        PriceList saved = priceListRepository.saveAndFlush(priceList);
        events.publishEvent(AuditLogEvent.of("PRICE_LIST_UPDATE", "PRICE_LIST", saved.getId(),
                saved.getCode(), null, Map.of("tier", saved.getTier(),
                        "active", String.valueOf(saved.isActive()))));
        return toDto(saved);
    }

    /**
     * Resolves the best price for a customer/product/quantity on a date: highest matching volume
     * break on an effective price list for the customer's tier; otherwise falls back to the
     * product sale price with {@code matched = false}.
     */
    @Transactional(readOnly = true)
    public ResolvedPriceDto resolve(UUID customerId, UUID productId, BigDecimal qty, LocalDate asOfDate) {
        String tier = masterDataFacade.findCustomerPriceTier(customerId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Customer not found: " + customerId));
        ProductInfo product = masterDataFacade.findProduct(productId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Product not found: " + productId));
        BigDecimal quantity = qty == null ? BigDecimal.ONE : qty;
        LocalDate asOf = asOfDate == null ? LocalDate.now() : asOfDate;

        PriceListRule bestRule = null;
        PriceList bestList = null;
        for (PriceList list : priceListRepository.findEffectiveByTier(tier, asOf)) {
            for (PriceListRule rule : list.getRules()) {
                if (!rule.getProductId().equals(productId) || rule.getMinQty().compareTo(quantity) > 0) {
                    continue;
                }
                if (bestRule == null
                        || rule.getMinQty().compareTo(bestRule.getMinQty()) > 0
                        || (rule.getMinQty().compareTo(bestRule.getMinQty()) == 0
                        && list.getEffectiveFrom().isAfter(bestList.getEffectiveFrom()))) {
                    bestRule = rule;
                    bestList = list;
                }
            }
        }
        if (bestRule == null) {
            BigDecimal salePrice = jdbcTemplate.query("select sale_price from products where id = ?",
                            (rs, rowNum) -> rs.getBigDecimal("sale_price"), productId)
                    .stream().filter(java.util.Objects::nonNull).findFirst()
                    .orElse(BigDecimal.ZERO);
            return new ResolvedPriceDto(false, null, null, null, tier, "VND",
                    scale(salePrice), BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP), null,
                    scale(salePrice), asOf);
        }
        BigDecimal discount = bestRule.getDiscountRate();
        BigDecimal finalPrice = bestRule.getUnitPrice()
                .multiply(BigDecimal.ONE.subtract(discount.divide(HUNDRED, 8, RoundingMode.HALF_UP)))
                .setScale(4, RoundingMode.HALF_UP);
        return new ResolvedPriceDto(true, bestList.getId(), bestList.getCode(), bestList.getName(),
                bestList.getTier(), bestList.getCurrency(), bestRule.getUnitPrice(), discount,
                bestRule.getMinQty(), finalPrice, asOf);
    }

    // ---------------------------------------------------------------- helpers

    private String validate(SavePriceListRequest request) {
        String tier = normalizeTier(request.tier());
        if (!TIERS.contains(tier)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Unsupported price tier " + request.tier(),
                    List.of(new AppException.FieldIssue("tier", "Must be RETAIL, WHOLESALE or VIP")));
        }
        if (request.effectiveTo() != null && request.effectiveTo().isBefore(request.effectiveFrom())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "effectiveTo must be on or after effectiveFrom",
                    List.of(new AppException.FieldIssue("effectiveTo", "Must be >= effectiveFrom")));
        }
        Set<String> keys = new HashSet<>();
        for (PriceListRuleRequest rule : request.rules()) {
            String key = rule.productId() + "|" + rule.minQty().stripTrailingZeros().toPlainString();
            if (!keys.add(key)) {
                throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                        "Duplicate price rule for the same product and minimum quantity");
            }
        }
        return tier;
    }

    private List<PriceListRule> buildRules(List<PriceListRuleRequest> requests) {
        List<PriceListRule> rules = new ArrayList<>();
        for (PriceListRuleRequest request : requests) {
            if (masterDataFacade.findProduct(request.productId()).isEmpty()) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Product not found: " + request.productId());
            }
            rules.add(new PriceListRule(request.productId(), request.minQty(), request.unitPrice(),
                    request.discountRate() == null ? BigDecimal.ZERO : request.discountRate(),
                    request.notes()));
        }
        return rules;
    }

    /** 409 DUPLICATE_RESOURCE when another active list of the same tier overlaps the window. */
    private void checkOverlapGuard(String tier, LocalDate effectiveFrom, LocalDate effectiveTo,
                                   List<PriceListRule> rules, UUID excludeListId) {
        for (PriceListRule rule : rules) {
            List<PriceListRule> conflicts = ruleRepository.findConflicts(tier, rule.getProductId(),
                    rule.getMinQty(), excludeListId);
            for (PriceListRule conflict : conflicts) {
                PriceList other = conflict.getPriceList();
                if (overlaps(effectiveFrom, effectiveTo, other.getEffectiveFrom(), other.getEffectiveTo())) {
                    throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                            "Product " + rule.getProductId() + " at min quantity " + rule.getMinQty()
                                    + " already has an overlapping " + tier + " price list rule ("
                                    + other.getCode() + ")");
                }
            }
        }
    }

    private boolean overlaps(LocalDate aFrom, LocalDate aTo, LocalDate bFrom, LocalDate bTo) {
        LocalDate aEnd = aTo == null ? LocalDate.MAX : aTo;
        LocalDate bEnd = bTo == null ? LocalDate.MAX : bTo;
        return !aFrom.isAfter(bEnd) && !bFrom.isAfter(aEnd);
    }

    private String normalizeTier(String tier) {
        return tier == null ? "" : tier.trim().toUpperCase(Locale.ROOT);
    }

    private BigDecimal scale(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private PriceListDto toDto(PriceList priceList) {
        List<UUID> productIds = priceList.getRules().stream().map(PriceListRule::getProductId).toList();
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);
        List<PriceListRuleDto> rules = priceList.getRules().stream()
                .sorted(Comparator.comparing((PriceListRule r) -> r.getProductId().toString())
                        .thenComparing(PriceListRule::getMinQty))
                .map(rule -> {
                    ProductInfo product = products.get(rule.getProductId());
                    return new PriceListRuleDto(rule.getId(), rule.getProductId(),
                            product == null ? null : product.sku(),
                            product == null ? null : product.name(),
                            rule.getMinQty(), rule.getUnitPrice(), rule.getDiscountRate(), rule.getNotes());
                })
                .toList();
        return new PriceListDto(priceList.getId(), priceList.getCode(), priceList.getName(),
                priceList.getTier(), priceList.getCurrency(), priceList.getEffectiveFrom(),
                priceList.getEffectiveTo(), priceList.isActive(), rules.size(),
                priceList.getVersion(), rules);
    }
}
