package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CompanySettingsResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateCompanySettingsRequest;
import com.gnurt.erp.modules.masterdata.application.mapper.MasterDataMapper;
import com.gnurt.erp.modules.masterdata.domain.CompanySettings;
import com.gnurt.erp.modules.masterdata.infrastructure.CompanySettingsRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class CompanySettingsService {

    private final CompanySettingsRepository repository;
    private final MasterDataMapper mapper;
    private final ApplicationEventPublisher events;

    public CompanySettingsService(CompanySettingsRepository repository,
                                  MasterDataMapper mapper,
                                  ApplicationEventPublisher events) {
        this.repository = repository;
        this.mapper = mapper;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public CompanySettingsResponse get() {
        return mapper.toResponse(load());
    }

    @Transactional
    public CompanySettingsResponse update(UpdateCompanySettingsRequest request) {
        CompanySettings settings = load();
        Map<String, Object> before = snapshot(settings);
        settings.update(trim(request.companyName()), request.taxCode(), request.baseCurrency(),
                request.address(), request.email(), request.phone(), request.logoUrl());
        Map<String, Object> after = snapshot(settings);
        events.publishEvent(AuditLogEvent.of("COMPANY_SETTINGS_UPDATE", "COMPANY_SETTINGS", settings.getId(),
                settings.getCompanyName(), before, after));
        return mapper.toResponse(settings);
    }

    private CompanySettings load() {
        return repository.findFirstByOrderByCreatedAtAsc()
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Company settings not initialised"));
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private Map<String, Object> snapshot(CompanySettings settings) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("companyName", settings.getCompanyName());
        snapshot.put("taxCode", settings.getTaxCode());
        snapshot.put("baseCurrency", settings.getBaseCurrency());
        snapshot.put("address", settings.getAddress());
        snapshot.put("email", settings.getEmail());
        snapshot.put("phone", settings.getPhone());
        snapshot.put("logoUrl", settings.getLogoUrl());
        return snapshot;
    }
}
