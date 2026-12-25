package com.gnurt.erp.modules.inventory.application;

import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.DispatchSerialsRequest;
import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.RegisterSerialsRequest;
import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.RegisterSerialsResponse;
import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.StockSerialDto;
import com.gnurt.erp.modules.inventory.api.dto.StockSerialDtos.WarrantyLookupDto;
import com.gnurt.erp.modules.inventory.domain.StockSerial;
import com.gnurt.erp.modules.inventory.infrastructure.StockSerialRepository;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Serial number tracking & warranty lookup (issue #105,
 * docs/design/issue-105-serial-warranty-tracking.md).
 */
@Service
public class StockSerialService {

    private final StockSerialRepository serialRepository;
    private final MasterDataFacade masterDataFacade;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher events;

    public StockSerialService(StockSerialRepository serialRepository,
                              MasterDataFacade masterDataFacade,
                              JdbcTemplate jdbcTemplate,
                              ApplicationEventPublisher events) {
        this.serialRepository = serialRepository;
        this.masterDataFacade = masterDataFacade;
        this.jdbcTemplate = jdbcTemplate;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<StockSerialDto> list(String search, UUID productId, UUID warehouseId,
                                             String status, Pageable pageable) {
        Specification<StockSerial> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("serialNo")), pattern));
            }
            if (productId != null) {
                predicates.add(cb.equal(root.get("productId"), productId));
            }
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouseId"), warehouseId));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status.trim().toUpperCase(Locale.ROOT)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<StockSerial> page = serialRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toDto);
    }

    @Transactional(readOnly = true)
    public WarrantyLookupDto warrantyLookup(String serialNo) {
        StockSerial serial = serialRepository.findBySerialNoIgnoreCase(serialNo.trim())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Serial number not found: " + serialNo));
        ProductInfo product = masterDataFacade.findProduct(serial.getProductId()).orElse(null);
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(serial.getWarehouseId()).orElse(null);
        String supplierName = serial.getSupplierId() == null ? null
                : masterDataFacade.findSupplier(serial.getSupplierId()).map(SupplierInfo::name).orElse(null);
        String customerName = serial.getCustomerId() == null ? null
                : masterDataFacade.findCustomer(serial.getCustomerId()).map(CustomerInfo::name).orElse(null);
        LocalDate today = LocalDate.now();
        LocalDate end = serial.getWarrantyEndDate();
        boolean underWarranty = end != null && !today.isAfter(end);
        Long daysRemaining = end == null ? null : ChronoUnit.DAYS.between(today, end);
        return new WarrantyLookupDto(
                serial.getSerialNo(),
                serial.getProductId(),
                product == null ? null : product.sku(),
                product == null ? null : product.name(),
                warehouse == null ? null : warehouse.code(),
                warehouse == null ? null : warehouse.name(),
                serial.getStatus(),
                supplierName,
                docNo("goods_receipt_notes", "grn_no", serial.getGrnId()),
                docNo("delivery_orders", "do_no", serial.getDoId()),
                customerName,
                serial.getReceivedDate(),
                serial.getDeliveredDate(),
                end,
                warrantyMonthsOf(serial.getProductId()),
                underWarranty,
                daysRemaining,
                serial.getNotes());
    }

    @Transactional
    public RegisterSerialsResponse register(RegisterSerialsRequest request) {
        if (masterDataFacade.findProduct(request.productId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Product not found: " + request.productId());
        }
        if (masterDataFacade.findWarehouse(request.warehouseId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Warehouse not found: " + request.warehouseId());
        }
        List<String> serials = normalize(request.serialNumbers());
        if (serials.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "At least one serial number is required",
                    List.of(new AppException.FieldIssue("serialNumbers", "Must not be empty")));
        }
        Set<String> unique = new HashSet<>();
        for (String serialNo : serials) {
            if (!unique.add(serialNo.toLowerCase(Locale.ROOT))) {
                throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                        "Duplicate serial number in the request: " + serialNo);
            }
        }
        List<StockSerial> existing = serialRepository.findBySerialNoIn(serials);
        if (!existing.isEmpty()) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                    "Serial number already registered: " + existing.get(0).getSerialNo(),
                    List.of(new AppException.FieldIssue("serialNumbers",
                            "Already registered: " + existing.get(0).getSerialNo())));
        }
        LocalDate receivedDate = request.receivedDate() == null ? LocalDate.now() : request.receivedDate();
        List<StockSerial> created = new ArrayList<>();
        for (String serialNo : serials) {
            created.add(new StockSerial(serialNo, request.productId(), request.warehouseId(),
                    request.grnId(), request.supplierId(), receivedDate, request.notes()));
        }
        List<StockSerial> saved = serialRepository.saveAllAndFlush(created);
        events.publishEvent(AuditLogEvent.of("SERIAL_REGISTER", "STOCK_SERIAL", null, null, null,
                Map.of("count", String.valueOf(saved.size()))));
        return new RegisterSerialsResponse(saved.size(), saved.stream().map(this::toDto).toList());
    }

    @Transactional
    public List<StockSerialDto> dispatch(DispatchSerialsRequest request) {
        List<String> serials = normalize(request.serialNumbers());
        if (serials.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "At least one serial number is required",
                    List.of(new AppException.FieldIssue("serialNumbers", "Must not be empty")));
        }
        LocalDate deliveredDate = request.deliveredDate() == null ? LocalDate.now() : request.deliveredDate();
        List<StockSerialDto> result = new ArrayList<>();
        for (String serialNo : serials) {
            StockSerial serial = serialRepository.findBySerialNoIgnoreCase(serialNo)
                    .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                            "Serial number not found: " + serialNo));
            serial.dispatch(request.doId(), request.customerId(), deliveredDate,
                    warrantyMonthsOf(serial.getProductId()));
            result.add(toDto(serial));
        }
        serialRepository.flush();
        events.publishEvent(AuditLogEvent.of("SERIAL_DISPATCH", "STOCK_SERIAL", null, null, null,
                Map.of("count", String.valueOf(result.size()))));
        return result;
    }

    // ---------------------------------------------------------------- helpers

    private List<String> normalize(List<String> serialNumbers) {
        if (serialNumbers == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String value : serialNumbers) {
            if (value != null && !value.isBlank()) {
                result.add(value.trim());
            }
        }
        return result;
    }

    private Integer warrantyMonthsOf(UUID productId) {
        return jdbcTemplate.query("select warranty_months from products where id = ?",
                        (rs, rowNum) -> rs.getInt("warranty_months"), productId)
                .stream().findFirst().orElse(12);
    }

    private String docNo(String table, String column, UUID id) {
        if (id == null) {
            return null;
        }
        return jdbcTemplate.query("select " + column + " from " + table + " where id = ?",
                        (rs, rowNum) -> rs.getString(1), id)
                .stream().findFirst().orElse(null);
    }

    private StockSerialDto toDto(StockSerial serial) {
        ProductInfo product = masterDataFacade.findProduct(serial.getProductId()).orElse(null);
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(serial.getWarehouseId()).orElse(null);
        String supplierName = serial.getSupplierId() == null ? null
                : masterDataFacade.findSupplier(serial.getSupplierId()).map(SupplierInfo::name).orElse(null);
        String customerName = serial.getCustomerId() == null ? null
                : masterDataFacade.findCustomer(serial.getCustomerId()).map(CustomerInfo::name).orElse(null);
        return new StockSerialDto(
                serial.getId(),
                serial.getSerialNo(),
                serial.getProductId(),
                product == null ? null : product.sku(),
                product == null ? null : product.name(),
                serial.getWarehouseId(),
                warehouse == null ? null : warehouse.code(),
                warehouse == null ? null : warehouse.name(),
                serial.getStatus(),
                serial.getGrnId(),
                docNo("goods_receipt_notes", "grn_no", serial.getGrnId()),
                serial.getSupplierId(),
                supplierName,
                serial.getCustomerId(),
                customerName,
                serial.getDoId(),
                docNo("delivery_orders", "do_no", serial.getDoId()),
                serial.getReceivedDate(),
                serial.getDeliveredDate(),
                serial.getWarrantyEndDate(),
                warrantyMonthsOf(serial.getProductId()),
                serial.getNotes(),
                serial.getVersion());
    }
}
