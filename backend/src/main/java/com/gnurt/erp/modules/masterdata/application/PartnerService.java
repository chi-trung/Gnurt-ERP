package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.ApSummaryResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.ArSummaryResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CreateCustomerRequest;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CreateSupplierRequest;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.CustomerResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.SupplierResponse;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.UpdateCustomerRequest;
import com.gnurt.erp.modules.masterdata.api.dto.PartnerDtos.UpdateSupplierRequest;
import com.gnurt.erp.modules.masterdata.application.mapper.PartnerMapper;
import com.gnurt.erp.modules.masterdata.domain.Customer;
import com.gnurt.erp.modules.masterdata.domain.Supplier;
import com.gnurt.erp.modules.masterdata.infrastructure.CustomerRepository;
import com.gnurt.erp.modules.masterdata.infrastructure.SupplierRepository;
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
 * Customer & supplier master data (docs/design/issue-22-masterdata-partners-api.md).
 *
 * <p>AR/AP summaries are computed from real receivables data; until the sales and
 * accounting modules land (Phase 3) there are no open invoices, so the totals are 0
 * and available credit equals the customer credit limit — never mock numbers.</p>
 */
@Service
public class PartnerService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    private final CustomerRepository customerRepository;
    private final SupplierRepository supplierRepository;
    private final PartnerMapper partnerMapper;
    private final ApplicationEventPublisher events;

    public PartnerService(CustomerRepository customerRepository,
                          SupplierRepository supplierRepository,
                          PartnerMapper partnerMapper,
                          ApplicationEventPublisher events) {
        this.customerRepository = customerRepository;
        this.supplierRepository = supplierRepository;
        this.partnerMapper = partnerMapper;
        this.events = events;
    }

    // ---------------------------------------------------------------- customers

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> listCustomers(String search, Boolean isActive, Pageable pageable) {
        Page<Customer> page = customerRepository.findAll(partnerSpecification(search, isActive), pageable);
        return PageResponse.of(page, partnerMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomer(UUID id) {
        return partnerMapper.toResponse(findCustomer(id));
    }

    @Transactional
    public CustomerResponse createCustomer(CreateCustomerRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (customerRepository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Customer code already exists: " + code);
        }
        Customer customer = new Customer(code, request.name().trim());
        customer.update(null, request.taxCode(), request.email(), request.phone(), request.address(),
                request.paymentTermsDays(), money(request.creditLimit()), request.isActive());
        Customer saved = customerRepository.save(customer);
        events.publishEvent(AuditLogEvent.of("CUSTOMER_CREATE", "CUSTOMER", saved.getId(), saved.getCode(),
                null, snapshot(saved)));
        return partnerMapper.toResponse(saved);
    }

    @Transactional
    public CustomerResponse updateCustomer(UUID id, UpdateCustomerRequest request) {
        Customer customer = findCustomer(id);
        if (request.version() != null && request.version() != customer.getVersion()) {
            throw new AppException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT,
                    "Customer was modified by another user (expected version " + request.version()
                            + ", current " + customer.getVersion() + ")");
        }
        Map<String, Object> before = snapshot(customer);
        customer.update(request.name() == null ? null : request.name().trim(), request.taxCode(),
                request.email(), request.phone(), request.address(), request.paymentTermsDays(),
                money(request.creditLimit()), request.isActive());
        customerRepository.saveAndFlush(customer);
        events.publishEvent(AuditLogEvent.of("CUSTOMER_UPDATE", "CUSTOMER", customer.getId(), customer.getCode(),
                before, snapshot(customer)));
        return partnerMapper.toResponse(customer);
    }

    @Transactional(readOnly = true)
    public ArSummaryResponse customerArSummary(UUID id) {
        Customer customer = findCustomer(id);
        BigDecimal totalReceivable = ZERO;
        BigDecimal overdue = ZERO;
        int openInvoices = 0;
        BigDecimal available = customer.getCreditLimit().subtract(totalReceivable).setScale(4, RoundingMode.HALF_UP);
        return new ArSummaryResponse(customer.getId(), customer.getCode(), customer.getName(),
                customer.getCreditLimit(), totalReceivable, overdue, openInvoices, available);
    }

    // ---------------------------------------------------------------- suppliers

    @Transactional(readOnly = true)
    public PageResponse<SupplierResponse> listSuppliers(String search, Boolean isActive, Pageable pageable) {
        Page<Supplier> page = supplierRepository.findAll(partnerSpecification(search, isActive), pageable);
        return PageResponse.of(page, partnerMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public SupplierResponse getSupplier(UUID id) {
        return partnerMapper.toResponse(findSupplier(id));
    }

    @Transactional
    public SupplierResponse createSupplier(CreateSupplierRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (supplierRepository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Supplier code already exists: " + code);
        }
        Supplier supplier = new Supplier(code, request.name().trim());
        supplier.update(null, request.taxCode(), request.email(), request.phone(), request.address(),
                request.paymentTermsDays(), request.isActive());
        Supplier saved = supplierRepository.save(supplier);
        events.publishEvent(AuditLogEvent.of("SUPPLIER_CREATE", "SUPPLIER", saved.getId(), saved.getCode(),
                null, snapshot(saved)));
        return partnerMapper.toResponse(saved);
    }

    @Transactional
    public SupplierResponse updateSupplier(UUID id, UpdateSupplierRequest request) {
        Supplier supplier = findSupplier(id);
        if (request.version() != null && request.version() != supplier.getVersion()) {
            throw new AppException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT,
                    "Supplier was modified by another user (expected version " + request.version()
                            + ", current " + supplier.getVersion() + ")");
        }
        Map<String, Object> before = snapshot(supplier);
        supplier.update(request.name() == null ? null : request.name().trim(), request.taxCode(),
                request.email(), request.phone(), request.address(), request.paymentTermsDays(),
                request.isActive());
        supplierRepository.saveAndFlush(supplier);
        events.publishEvent(AuditLogEvent.of("SUPPLIER_UPDATE", "SUPPLIER", supplier.getId(), supplier.getCode(),
                before, snapshot(supplier)));
        return partnerMapper.toResponse(supplier);
    }

    @Transactional(readOnly = true)
    public ApSummaryResponse supplierApSummary(UUID id) {
        Supplier supplier = findSupplier(id);
        return new ApSummaryResponse(supplier.getId(), supplier.getCode(), supplier.getName(),
                ZERO, ZERO, 0);
    }

    // ---------------------------------------------------------------- helpers

    private <T> Specification<T> partnerSpecification(String search, Boolean isActive) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)));
            }
            if (isActive != null) {
                predicates.add(cb.equal(root.get("active"), isActive));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private Customer findCustomer(UUID id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Customer not found: " + id));
    }

    private Supplier findSupplier(UUID id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Supplier not found: " + id));
    }

    private BigDecimal money(BigDecimal value) {
        return ProductService.money(value, null);
    }

    private Map<String, Object> snapshot(Customer customer) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", customer.getCode());
        snapshot.put("name", customer.getName());
        snapshot.put("paymentTermsDays", customer.getPaymentTermsDays());
        snapshot.put("creditLimit", customer.getCreditLimit().toPlainString());
        snapshot.put("isActive", customer.isActive());
        return snapshot;
    }

    private Map<String, Object> snapshot(Supplier supplier) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", supplier.getCode());
        snapshot.put("name", supplier.getName());
        snapshot.put("paymentTermsDays", supplier.getPaymentTermsDays());
        snapshot.put("isActive", supplier.isActive());
        return snapshot;
    }
}
