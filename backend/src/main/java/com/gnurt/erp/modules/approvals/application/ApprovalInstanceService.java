package com.gnurt.erp.modules.approvals.application;

import com.gnurt.erp.modules.approvals.api.ApprovalEngineFacade;
import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.ApprovalInstanceDto;
import com.gnurt.erp.modules.approvals.api.dto.ApprovalDtos.ApprovalInstanceStepDto;
import com.gnurt.erp.modules.approvals.domain.ApprovalInstance;
import com.gnurt.erp.modules.approvals.domain.ApprovalInstanceStep;
import com.gnurt.erp.modules.approvals.domain.ApprovalRule;
import com.gnurt.erp.modules.approvals.domain.ApprovalRuleStep;
import com.gnurt.erp.modules.approvals.infrastructure.ApprovalInstanceRepository;
import com.gnurt.erp.modules.approvals.infrastructure.ApprovalRuleRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Runs multi-level approval instances: initiation on document submit, step-by-step approval and
 * rejection (issue #108).
 */
@Service
public class ApprovalInstanceService implements ApprovalEngineFacade {

    private final ApprovalInstanceRepository instanceRepository;
    private final ApprovalRuleRepository ruleRepository;
    private final ApplicationEventPublisher events;

    public ApprovalInstanceService(ApprovalInstanceRepository instanceRepository,
                                   ApprovalRuleRepository ruleRepository,
                                   ApplicationEventPublisher events) {
        this.instanceRepository = instanceRepository;
        this.ruleRepository = ruleRepository;
        this.events = events;
    }

    @Override
    @Transactional
    public Optional<ApprovalInstanceSummary> initiate(String docType, UUID docId, String docNo, BigDecimal amount) {
        String type = normalizeDocType(docType);
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;

        List<ApprovalInstance> existing = instanceRepository.findPendingByDocument(type, docId);
        if (!existing.isEmpty()) {
            return Optional.of(summary(existing.get(0)));
        }

        Optional<ApprovalRule> matched = ruleRepository.findActiveByDocType(type).stream()
                .filter(rule -> value.compareTo(rule.getMinAmount()) >= 0)
                .filter(rule -> rule.getMaxAmount() == null || value.compareTo(rule.getMaxAmount()) < 0)
                .findFirst();
        if (matched.isEmpty() || matched.get().getSteps().isEmpty()) {
            return Optional.empty();
        }
        ApprovalRule rule = matched.get();
        List<ApprovalRuleStep> ruleSteps = rule.getSteps().stream()
                .sorted(Comparator.comparingInt(ApprovalRuleStep::getStepOrder))
                .toList();
        ApprovalInstance instance = new ApprovalInstance(type, docId, docNo, rule.getId(), ruleSteps.size());
        int position = 0;
        for (ApprovalRuleStep ruleStep : ruleSteps) {
            ApprovalInstanceStep step = new ApprovalInstanceStep(ruleStep.getStepOrder(),
                    ruleStep.getRequiredRoleCode(), ruleStep.getStepLabel());
            instance.addStep(step, position == 0);
            position++;
        }
        ApprovalInstance saved = instanceRepository.saveAndFlush(instance);
        events.publishEvent(AuditLogEvent.of("APPROVAL_INSTANCE_INITIATE", "APPROVAL_INSTANCE",
                saved.getId(), saved.getDocNo(), null,
                Map.of("docType", saved.getDocType(), "rule", rule.getCode(),
                        "totalSteps", String.valueOf(saved.getTotalSteps()))));
        return Optional.of(summary(saved));
    }

    @Transactional(readOnly = true)
    public List<ApprovalInstanceDto> list(String docType, UUID docId) {
        String type = docType == null || docType.isBlank() ? null : normalizeDocType(docType);
        return instanceRepository.searchWithSteps(type, docId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public ApprovalInstanceDto get(UUID id) {
        ApprovalInstance instance = instanceRepository.findWithStepsById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Approval instance not found: " + id));
        return toDto(instance);
    }

    @Transactional
    public ApprovalInstanceDto act(UUID id, String actionRaw, String reason, Authentication authentication) {
        String action = actionRaw == null ? "" : actionRaw.trim().toUpperCase(Locale.ROOT);
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "action must be APPROVE or REJECT",
                    List.of(new AppException.FieldIssue("action", "Must be APPROVE or REJECT")));
        }
        ApprovalInstance instance = instanceRepository.findWithStepsById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Approval instance not found: " + id));
        if (!"PENDING".equals(instance.getStatus())) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Approval instance is already " + instance.getStatus());
        }
        ApprovalInstanceStep currentStep = instance.getSteps().stream()
                .filter(step -> step.getStepOrder() == instance.getCurrentStep())
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                        "No pending approval step found for step " + instance.getCurrentStep()));

        Set<String> authorities = authentication == null ? Set.of()
                : authentication.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .collect(Collectors.toSet());
        boolean allowed = authorities.contains("ROLE_" + currentStep.getRequiredRoleCode())
                || authorities.contains("ROLE_ADMIN");
        if (!allowed) {
            throw new AppException(ErrorCode.FORBIDDEN,
                    "This approval step requires the role " + currentStep.getRequiredRoleCode());
        }

        UUID actorId = actorId(authentication);
        if ("APPROVE".equals(action)) {
            currentStep.recordAction("APPROVED", actorId, reason);
            instance.advanceAfterApprove();
        } else {
            if (reason == null || reason.isBlank()) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "A rejection reason is required",
                        List.of(new AppException.FieldIssue("reason", "Rejection reason is required")));
            }
            currentStep.recordAction("REJECTED", actorId, reason.trim());
            instance.reject();
        }
        instanceRepository.saveAndFlush(instance);
        events.publishEvent(AuditLogEvent.of("APPROVAL_INSTANCE_" + action, "APPROVAL_INSTANCE",
                instance.getId(), instance.getDocNo(), null,
                Map.of("docType", instance.getDocType(), "step", String.valueOf(currentStep.getStepOrder()),
                        "status", instance.getStatus())));
        return toDto(instance);
    }

    // ---------------------------------------------------------------- helpers

    private String normalizeDocType(String docType) {
        String type = docType == null ? "" : docType.trim().toUpperCase(Locale.ROOT);
        if (!ApprovalRuleService.DOC_TYPES.contains(type)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Unsupported docType " + docType,
                    List.of(new AppException.FieldIssue("docType",
                            "Must be one of PR, PO, SO, STOCK_ADJUSTMENT, LEAVE_REQUEST")));
        }
        return type;
    }

    private UUID actorId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private ApprovalInstanceSummary summary(ApprovalInstance instance) {
        return new ApprovalInstanceSummary(instance.getId(), instance.getDocType(), instance.getDocId(),
                instance.getDocNo(), instance.getStatus(), instance.getCurrentStep(), instance.getTotalSteps());
    }

    private ApprovalInstanceDto toDto(ApprovalInstance instance) {
        String ruleName = instance.getRuleId() == null ? null
                : ruleRepository.findById(instance.getRuleId()).map(ApprovalRule::getName).orElse(null);
        List<ApprovalInstanceStepDto> steps = instance.getSteps().stream()
                .sorted(Comparator.comparingInt(ApprovalInstanceStep::getStepOrder))
                .map(step -> new ApprovalInstanceStepDto(step.getId(), step.getStepOrder(),
                        step.getRequiredRoleCode(), step.getStepLabel(), step.getStatus(),
                        step.getActedBy(), step.getActedAt(), step.getReason()))
                .toList();
        return new ApprovalInstanceDto(instance.getId(), instance.getDocType(), instance.getDocId(),
                instance.getDocNo(), instance.getRuleId(), ruleName, instance.getCurrentStep(),
                instance.getTotalSteps(), instance.getStatus(), instance.getCreatedAt(),
                instance.getUpdatedAt(), steps);
    }
}
