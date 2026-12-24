package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateUomRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UomResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateUomRequest;
import com.gnurt.erp.modules.masterdata.application.mapper.MasterDataMapper;
import com.gnurt.erp.modules.masterdata.domain.Uom;
import com.gnurt.erp.modules.masterdata.infrastructure.UomRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class UomService {

    private final UomRepository repository;
    private final MasterDataMapper mapper;
    private final ApplicationEventPublisher events;

    public UomService(UomRepository repository, MasterDataMapper mapper, ApplicationEventPublisher events) {
        this.repository = repository;
        this.mapper = mapper;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<UomResponse> list() {
        return repository.findAllByOrderByCodeAsc().stream().map(mapper::toResponse).toList();
    }

    @Transactional
    public UomResponse create(CreateUomRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (repository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "UoM code already exists: " + code);
        }
        Uom uom = new Uom(code, request.name().trim());
        if (request.isActive() != null && !request.isActive()) {
            uom.update(null, false);
        }
        Uom saved = repository.save(uom);
        events.publishEvent(AuditLogEvent.of("UOM_CREATE", "UOM", saved.getId(), saved.getCode(),
                null, snapshot(saved)));
        return mapper.toResponse(saved);
    }

    @Transactional
    public UomResponse update(UUID id, UpdateUomRequest request) {
        Uom uom = repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "UoM not found: " + id));
        Map<String, Object> before = snapshot(uom);
        uom.update(request.name() == null ? null : request.name().trim(), request.isActive());
        events.publishEvent(AuditLogEvent.of("UOM_UPDATE", "UOM", uom.getId(), uom.getCode(), before, snapshot(uom)));
        return mapper.toResponse(uom);
    }

    private Map<String, Object> snapshot(Uom uom) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", uom.getCode());
        snapshot.put("name", uom.getName());
        snapshot.put("isActive", uom.isActive());
        return snapshot;
    }
}
