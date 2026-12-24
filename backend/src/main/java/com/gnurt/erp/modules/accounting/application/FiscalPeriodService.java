package com.gnurt.erp.modules.accounting.application;

import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.CreateFiscalPeriodRequest;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.FiscalPeriodResponse;
import com.gnurt.erp.modules.accounting.domain.FiscalPeriod;
import com.gnurt.erp.modules.accounting.infrastructure.FiscalPeriodRepository;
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

@Service
public class FiscalPeriodService {

    private final FiscalPeriodRepository repository;
    private final ApplicationEventPublisher events;

    public FiscalPeriodService(FiscalPeriodRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<FiscalPeriodResponse> list() {
        return repository.findAllByOrderByStartDateAsc().stream().map(this::toResponse).toList();
    }

    @Transactional
    public FiscalPeriodResponse create(CreateFiscalPeriodRequest request) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "End date must be on or after the start date",
                    List.of(new AppException.FieldIssue("endDate", "End date must be >= start date")));
        }
        String code = request.code().trim();
        if (repository.existsByCode(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Fiscal period already exists: " + code);
        }
        FiscalPeriod period = repository.save(new FiscalPeriod(code, request.startDate(), request.endDate()));
        events.publishEvent(AuditLogEvent.of("FISCAL_PERIOD_CREATE", "FISCAL_PERIOD", period.getId(), period.getCode(),
                null, snapshot(period)));
        return toResponse(period);
    }

    @Transactional
    public FiscalPeriodResponse close(UUID id, String reason, UUID actorId) {
        FiscalPeriod period = find(id);
        period.close(actorId);
        repository.saveAndFlush(period);
        Map<String, Object> after = snapshot(period);
        after.put("reason", reason);
        events.publishEvent(AuditLogEvent.of("FISCAL_PERIOD_CLOSE", "FISCAL_PERIOD", period.getId(), period.getCode(),
                null, after));
        return toResponse(period);
    }

    @Transactional
    public FiscalPeriodResponse reopen(UUID id) {
        FiscalPeriod period = find(id);
        period.reopen();
        repository.saveAndFlush(period);
        events.publishEvent(AuditLogEvent.of("FISCAL_PERIOD_REOPEN", "FISCAL_PERIOD", period.getId(),
                period.getCode(), null, snapshot(period)));
        return toResponse(period);
    }

    private FiscalPeriod find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Fiscal period not found: " + id));
    }

    private FiscalPeriodResponse toResponse(FiscalPeriod period) {
        return new FiscalPeriodResponse(period.getId(), period.getCode(), period.getStartDate(),
                period.getEndDate(), period.getStatus().name(), period.getClosedAt());
    }

    private Map<String, Object> snapshot(FiscalPeriod period) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", period.getCode());
        snapshot.put("startDate", period.getStartDate().toString());
        snapshot.put("endDate", period.getEndDate().toString());
        snapshot.put("status", period.getStatus().name());
        return snapshot;
    }
}
