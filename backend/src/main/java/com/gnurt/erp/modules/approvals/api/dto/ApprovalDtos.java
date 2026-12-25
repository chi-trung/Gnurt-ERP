package com.gnurt.erp.modules.approvals.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Payloads for /api/v1/approvals (issue #108). Field names match
 * frontend/src/api/phase7GovApi.ts (#108 section).
 */
public final class ApprovalDtos {

    private ApprovalDtos() {
    }

    public record ApprovalRuleStepDto(
            UUID id,
            int stepOrder,
            String requiredRoleCode,
            String stepLabel) {
    }

    public record ApprovalRuleDto(
            UUID id,
            String code,
            String name,
            String docType,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            boolean isActive,
            int priority,
            List<ApprovalRuleStepDto> steps) {
    }

    public record SaveApprovalRuleStepRequest(
            @Min(value = 1, message = "stepOrder must be >= 1") int stepOrder,
            @NotBlank(message = "requiredRoleCode is required") @Size(max = 40) String requiredRoleCode,
            @NotBlank(message = "stepLabel is required") @Size(max = 120) String stepLabel) {
    }

    public record SaveApprovalRuleRequest(
            @NotBlank(message = "code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "code must be uppercase letters, digits, dash or underscore")
            @Size(max = 64) String code,
            @NotBlank(message = "name is required") @Size(max = 160) String name,
            @NotBlank(message = "docType is required") String docType,
            @NotNull(message = "minAmount is required") @DecimalMin(value = "0") BigDecimal minAmount,
            BigDecimal maxAmount,
            Boolean isActive,
            @Min(value = 0, message = "priority must be >= 0") Integer priority,
            @NotEmpty(message = "At least one approval step is required")
            List<@Valid SaveApprovalRuleStepRequest> steps) {
    }

    public record ApprovalInstanceStepDto(
            UUID id,
            int stepOrder,
            String requiredRoleCode,
            String stepLabel,
            String status,
            UUID actedBy,
            Instant actedAt,
            String reason) {
    }

    public record ApprovalInstanceDto(
            UUID id,
            String docType,
            UUID docId,
            String docNo,
            UUID ruleId,
            String ruleName,
            int currentStep,
            int totalSteps,
            String status,
            Instant createdAt,
            Instant updatedAt,
            List<ApprovalInstanceStepDto> steps) {
    }

    public record ActApprovalInstanceRequest(
            @NotBlank(message = "action is required") String action,
            @Size(max = 500) String reason) {
    }

    public record InitiateApprovalRequest(
            @NotBlank(message = "docType is required") String docType,
            @NotNull(message = "docId is required") UUID docId,
            @NotBlank(message = "docNo is required") String docNo,
            @DecimalMin(value = "0") BigDecimal amount) {
    }
}
