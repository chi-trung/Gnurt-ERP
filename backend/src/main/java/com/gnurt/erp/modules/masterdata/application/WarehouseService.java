package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.identity.api.IdentityFacade;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.BranchResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateWarehouseRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateWarehouseRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.WarehouseResponse;
import com.gnurt.erp.modules.masterdata.application.mapper.MasterDataMapper;
import com.gnurt.erp.modules.masterdata.domain.Warehouse;
import com.gnurt.erp.modules.masterdata.infrastructure.WarehouseRepository;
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
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class WarehouseService {

    private final WarehouseRepository repository;
    private final MasterDataMapper mapper;
    private final IdentityFacade identityFacade;
    private final ApplicationEventPublisher events;

    public WarehouseService(WarehouseRepository repository,
                            MasterDataMapper mapper,
                            IdentityFacade identityFacade,
                            ApplicationEventPublisher events) {
        this.repository = repository;
        this.mapper = mapper;
        this.identityFacade = identityFacade;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<WarehouseResponse> list() {
        Map<UUID, BranchResponse> branches = branchIndex();
        return repository.findAllByOrderByCodeAsc().stream()
                .map(warehouse -> toResponse(warehouse, branches))
                .toList();
    }

    @Transactional
    public WarehouseResponse create(CreateWarehouseRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (repository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Warehouse code already exists: " + code);
        }
        Map<UUID, BranchResponse> branches = branchIndex();
        requireBranch(request.branchId(), branches);

        Warehouse warehouse = new Warehouse(request.branchId(), code, request.name().trim(), request.address());
        if (request.isActive() != null && !request.isActive()) {
            warehouse.update(null, null, null, false);
        }
        Warehouse saved = repository.save(warehouse);
        events.publishEvent(AuditLogEvent.of("WAREHOUSE_CREATE", "WAREHOUSE", saved.getId(), saved.getCode(),
                null, snapshot(saved)));
        return toResponse(saved, branches);
    }

    @Transactional
    public WarehouseResponse update(UUID id, UpdateWarehouseRequest request) {
        Warehouse warehouse = repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Warehouse not found: " + id));
        Map<UUID, BranchResponse> branches = branchIndex();
        if (request.branchId() != null) {
            requireBranch(request.branchId(), branches);
        }
        Map<String, Object> before = snapshot(warehouse);
        warehouse.update(request.branchId(), request.name() == null ? null : request.name().trim(),
                request.address(), request.isActive());
        Map<String, Object> after = snapshot(warehouse);
        events.publishEvent(AuditLogEvent.of("WAREHOUSE_UPDATE", "WAREHOUSE", warehouse.getId(), warehouse.getCode(),
                before, after));
        return toResponse(warehouse, branches);
    }

    private Map<UUID, BranchResponse> branchIndex() {
        return identityFacade.listBranches().stream()
                .collect(Collectors.toMap(BranchResponse::id, Function.identity()));
    }

    private void requireBranch(UUID branchId, Map<UUID, BranchResponse> branches) {
        if (!branches.containsKey(branchId)) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Branch not found: " + branchId);
        }
    }

    private WarehouseResponse toResponse(Warehouse warehouse, Map<UUID, BranchResponse> branches) {
        BranchResponse branch = branches.get(warehouse.getBranchId());
        return mapper.toResponse(warehouse,
                branch != null ? branch.code() : null,
                branch != null ? branch.name() : null);
    }

    private Map<String, Object> snapshot(Warehouse warehouse) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", warehouse.getCode());
        snapshot.put("name", warehouse.getName());
        snapshot.put("address", warehouse.getAddress());
        snapshot.put("branchId", warehouse.getBranchId());
        snapshot.put("isActive", warehouse.isActive());
        return snapshot;
    }
}
