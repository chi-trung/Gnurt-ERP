package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CategoryResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateCategoryRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateCategoryRequest;
import com.gnurt.erp.modules.masterdata.application.mapper.MasterDataMapper;
import com.gnurt.erp.modules.masterdata.domain.Category;
import com.gnurt.erp.modules.masterdata.infrastructure.CategoryRepository;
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
public class CategoryService {

    private final CategoryRepository repository;
    private final MasterDataMapper mapper;
    private final ApplicationEventPublisher events;

    public CategoryService(CategoryRepository repository, MasterDataMapper mapper,
                           ApplicationEventPublisher events) {
        this.repository = repository;
        this.mapper = mapper;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list() {
        return repository.findAllByOrderByCodeAsc().stream().map(mapper::toResponse).toList();
    }

    @Transactional
    public CategoryResponse create(CreateCategoryRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (repository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Category code already exists: " + code);
        }
        if (request.parentId() != null && !repository.existsById(request.parentId())) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Parent category not found: " + request.parentId());
        }
        Category category = new Category(request.parentId(), code, request.name().trim());
        if (request.isActive() != null && !request.isActive()) {
            category.update(null, null, false);
        }
        Category saved = repository.save(category);
        events.publishEvent(AuditLogEvent.of("CATEGORY_CREATE", "CATEGORY", saved.getId(), saved.getCode(),
                null, snapshot(saved)));
        return mapper.toResponse(saved);
    }

    @Transactional
    public CategoryResponse update(UUID id, UpdateCategoryRequest request) {
        Category category = repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Category not found: " + id));
        if (request.parentId() != null && !repository.existsById(request.parentId())) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Parent category not found: " + request.parentId());
        }
        Map<String, Object> before = snapshot(category);
        category.update(request.parentId(), request.name() == null ? null : request.name().trim(),
                request.isActive());
        events.publishEvent(AuditLogEvent.of("CATEGORY_UPDATE", "CATEGORY", category.getId(), category.getCode(),
                before, snapshot(category)));
        return mapper.toResponse(category);
    }

    private Map<String, Object> snapshot(Category category) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", category.getCode());
        snapshot.put("name", category.getName());
        snapshot.put("parentId", category.getParentId());
        snapshot.put("isActive", category.isActive());
        return snapshot;
    }
}
