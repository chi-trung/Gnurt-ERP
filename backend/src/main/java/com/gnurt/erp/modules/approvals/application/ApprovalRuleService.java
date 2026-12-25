package com.gnurt.erp.modules.approvals.application;

import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.ApprovalRuleDto;
import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.ApprovalRuleStepDto;
import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.SaveApprovalRuleRequest;
import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.SaveApprovalRuleStepRequest;
import com.gnurt.erp.modules.approvals.domain.ApprovalRule;
import com.gnurt.erp.modules.approvals.domain.ApprovalRuleStep;
import com.gnurt.erp.modules.approvals.infrastructure.ApprovalRuleRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * CRUD for configurable approval rules (issue #108).
 */
@Service
public class ApprovalRuleService {

    public static final Set<String> DOC_TYPES = Set.of("PR", "PO", "SO", "STOCK_ADJUSTMENT", "LEAVE_REQUEST");

    private final ApprovalRuleRepository repository;
    private final ApplicationEventPublisher events;

    public ApprovalRuleService(ApprovalRuleRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<ApprovalRuleDto> list() {
        return repository.findAllWithSteps().stream().map(this::toDto).toList();
    }

    @Transactional
    public ApprovalRuleDto create(SaveApprovalRuleRequest request) {
        String docType = validate(request);
        if (repository.existsByCode(request.code())) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                    "An approval rule with code " + request.code() + " already exists");
        }
        ApprovalRule rule = new ApprovalRule(request.code(), request.name().trim(), docType,
                request.minAmount(), request.maxAmount(),
                request.isActive() == null || request.isActive(),
                request.priority() == null ? 10 : request.priority());
        rule.replaceSteps(buildSteps(request.steps()));
        ApprovalRule saved = repository.saveAndFlush(rule);
        events.publishEvent(AuditLogEvent.of("APPROVAL_RULE_CREATE", "APPROVAL_RULE", saved.getId(),
                saved.getCode(), null, Map.of("docType", saved.getDocType(),
                        "steps", String.valueOf(saved.getSteps().size()))));
        return toDto(saved);
    }

    @Transactional
    public ApprovalRuleDto update(UUID id, SaveApprovalRuleRequest request) {
        String docType = validate(request);
        ApprovalRule rule = repository.findWithStepsById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Approval rule not found: " + id));
        if (!rule.getCode().equals(request.code()) && repository.existsByCode(request.code())) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE,
                    "An approval rule with code " + request.code() + " already exists");
        }
        rule.update(request.code(), request.name().trim(), docType, request.minAmount(),
                request.maxAmount(), request.isActive() == null || request.isActive(),
                request.priority() == null ? 10 : request.priority());
        rule.replaceSteps(List.of());
        repository.saveAndFlush(rule);
        rule.replaceSteps(buildSteps(request.steps()));
        ApprovalRule saved = repository.saveAndFlush(rule);
        events.publishEvent(AuditLogEvent.of("APPROVAL_RULE_UPDATE", "APPROVAL_RULE", saved.getId(),
                saved.getCode(), null, Map.of("docType", saved.getDocType(),
                        "active", String.valueOf(saved.isActive()))));
        return toDto(saved);
    }

    private String validate(SaveApprovalRuleRequest request) {
        String docType = request.docType() == null ? "" : request.docType().trim().toUpperCase(Locale.ROOT);
        if (!DOC_TYPES.contains(docType)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Unsupported docType " + request.docType(),
                    List.of(new AppException.FieldIssue("docType",
                            "Must be one of PR, PO, SO, STOCK_ADJUSTMENT, LEAVE_REQUEST")));
        }
        if (request.maxAmount() != null && request.maxAmount().compareTo(request.minAmount()) < 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "maxAmount must be >= minAmount",
                    List.of(new AppException.FieldIssue("maxAmount", "Must be >= minAmount")));
        }
        Set<Integer> orders = new HashSet<>();
        for (SaveApprovalRuleStepRequest step : request.steps()) {
            if (!orders.add(step.stepOrder())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate stepOrder " + step.stepOrder(),
                        List.of(new AppException.FieldIssue("steps", "stepOrder values must be unique")));
            }
        }
        return docType;
    }

    private List<ApprovalRuleStep> buildSteps(List<SaveApprovalRuleStepRequest> requests) {
        List<ApprovalRuleStep> steps = new ArrayList<>();
        List<SaveApprovalRuleStepRequest> sorted = requests.stream()
                .sorted(Comparator.comparingInt(SaveApprovalRuleStepRequest::stepOrder))
                .toList();
        for (SaveApprovalRuleStepRequest step : sorted) {
            steps.add(new ApprovalRuleStep(step.stepOrder(),
                    step.requiredRoleCode().trim().toUpperCase(Locale.ROOT), step.stepLabel().trim()));
        }
        return steps;
    }

    ApprovalRuleDto toDto(ApprovalRule rule) {
        List<ApprovalRuleStepDto> steps = rule.getSteps().stream()
                .sorted(Comparator.comparingInt(ApprovalRuleStep::getStepOrder))
                .map(step -> new ApprovalRuleStepDto(step.getId(), step.getStepOrder(),
                        step.getRequiredRoleCode(), step.getStepLabel()))
                .toList();
        return new ApprovalRuleDto(rule.getId(), rule.getCode(), rule.getName(), rule.getDocType(),
                rule.getMinAmount(), rule.getMaxAmount(), rule.isActive(), rule.getPriority(), steps);
    }

    /** Exposed for the instance service so no extra repository query is needed. */
    BigDecimal minAmount(ApprovalRule rule) {
        return rule.getMinAmount();
    }
}
