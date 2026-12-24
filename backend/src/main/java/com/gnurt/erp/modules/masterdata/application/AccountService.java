package com.gnurt.erp.modules.masterdata.application;

import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.AccountResponse;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.CreateAccountRequest;
import com.gnurt.erp.modules.masterdata.api.dto.MasterDataDtos.UpdateAccountRequest;
import com.gnurt.erp.modules.masterdata.application.mapper.MasterDataMapper;
import com.gnurt.erp.modules.masterdata.domain.Account;
import com.gnurt.erp.modules.masterdata.infrastructure.AccountRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Chart of Accounts management (docs/01-domain-overview.md §3, issue #5).
 */
@Service
public class AccountService {

    private final AccountRepository repository;
    private final MasterDataMapper mapper;
    private final ApplicationEventPublisher events;

    public AccountService(AccountRepository repository, MasterDataMapper mapper,
                          ApplicationEventPublisher events) {
        this.repository = repository;
        this.mapper = mapper;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> list() {
        return repository.findAllByOrderByCodeAsc().stream().map(mapper::toResponse).toList();
    }

    @Transactional
    public AccountResponse create(CreateAccountRequest request) {
        String code = request.code().trim();
        if (repository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Account code already exists: " + code);
        }
        if (request.parentId() != null && !repository.existsById(request.parentId())) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Parent account not found: " + request.parentId());
        }
        boolean postable = request.isPostable() == null || request.isPostable();
        Account account = new Account(code, request.name().trim(), request.accountType(),
                request.normalBalance(), request.parentId(), postable);
        if (request.isActive() != null && !request.isActive()) {
            account.update(null, null, null, null, null, false);
        }
        Account saved = repository.save(account);
        events.publishEvent(AuditLogEvent.of("ACCOUNT_CREATE", "ACCOUNT", saved.getId(), saved.getCode(),
                null, snapshot(saved)));
        return mapper.toResponse(saved);
    }

    @Transactional
    public AccountResponse update(UUID id, UpdateAccountRequest request) {
        Account account = repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Account not found: " + id));
        if (request.parentId() != null && !repository.existsById(request.parentId())) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Parent account not found: " + request.parentId());
        }
        Map<String, Object> before = snapshot(account);
        account.update(request.name() == null ? null : request.name().trim(),
                request.accountType(), request.normalBalance(), request.parentId(),
                request.isPostable(), request.isActive());
        events.publishEvent(AuditLogEvent.of("ACCOUNT_UPDATE", "ACCOUNT", account.getId(), account.getCode(),
                before, snapshot(account)));
        return mapper.toResponse(account);
    }

    private Map<String, Object> snapshot(Account account) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", account.getCode());
        snapshot.put("name", account.getName());
        snapshot.put("accountType", account.getAccountType().name());
        snapshot.put("normalBalance", account.getNormalBalance().name());
        snapshot.put("parentId", account.getParentId());
        snapshot.put("isPostable", account.isPostable());
        snapshot.put("isActive", account.isActive());
        return snapshot;
    }
}
