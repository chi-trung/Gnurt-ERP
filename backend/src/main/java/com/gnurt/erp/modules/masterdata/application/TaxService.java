package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateTaxRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.TaxResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateTaxRequest;
import com.gnurt.erp.modules.masterdata.application.mapper.MasterDataMapper;
import com.gnurt.erp.modules.masterdata.domain.Tax;
import com.gnurt.erp.modules.masterdata.infrastructure.TaxRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class TaxService {

    private final TaxRepository repository;
    private final MasterDataMapper mapper;
    private final ApplicationEventPublisher events;

    public TaxService(TaxRepository repository, MasterDataMapper mapper, ApplicationEventPublisher events) {
        this.repository = repository;
        this.mapper = mapper;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<TaxResponse> list() {
        return repository.findAllByOrderByCodeAsc().stream().map(mapper::toResponse).toList();
    }

    @Transactional
    public TaxResponse create(CreateTaxRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (repository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Tax code already exists: " + code);
        }
        boolean makeDefault = Boolean.TRUE.equals(request.isDefault());
        if (makeDefault) {
            clearDefault();
        }
        Tax tax = new Tax(code, request.name().trim(), normalizeRate(request.rate()), makeDefault);
        if (request.isActive() != null && !request.isActive()) {
            tax.update(null, null, null, false);
        }
        Tax saved = repository.save(tax);
        events.publishEvent(AuditLogEvent.of("TAX_CREATE", "TAX", saved.getId(), saved.getCode(),
                null, snapshot(saved)));
        return mapper.toResponse(saved);
    }

    @Transactional
    public TaxResponse update(UUID id, UpdateTaxRequest request) {
        Tax tax = repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Tax not found: " + id));
        if (Boolean.TRUE.equals(request.isDefault())) {
            clearDefault();
        }
        Map<String, Object> before = snapshot(tax);
        tax.update(request.name() == null ? null : request.name().trim(),
                request.rate() == null ? null : normalizeRate(request.rate()),
                request.isDefault(), request.isActive());
        events.publishEvent(AuditLogEvent.of("TAX_UPDATE", "TAX", tax.getId(), tax.getCode(),
                before, snapshot(tax)));
        return mapper.toResponse(tax);
    }

    private void clearDefault() {
        repository.findFirstByDefaultTaxTrue().ifPresent(existing -> existing.update(null, null, false, null));
    }

    /** Tax rates are NUMERIC(7,4): scale 4, HALF_UP. */
    private java.math.BigDecimal normalizeRate(java.math.BigDecimal rate) {
        return rate == null ? java.math.BigDecimal.ZERO : rate.setScale(4, RoundingMode.HALF_UP);
    }

    private Map<String, Object> snapshot(Tax tax) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", tax.getCode());
        snapshot.put("name", tax.getName());
        snapshot.put("rate", tax.getRate().toPlainString());
        snapshot.put("isDefault", tax.isDefaultTax());
        snapshot.put("isActive", tax.isActive());
        return snapshot;
    }
}
