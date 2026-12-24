package com.gnurt.erp.modules.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Branch / department payloads exposed through {@code IdentityFacade} and the
 * /api/v1/masterdata/branches and /departments endpoints.
 */
public final class OrgDtos {

    private OrgDtos() {
    }

    public record CreateBranchRequest(
            @NotBlank(message = "Branch code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Branch code must be uppercase letters, digits, dash or underscore")
            String code,
            @NotBlank(message = "Branch name is required")
            @Size(max = 128, message = "Branch name must not exceed 128 characters")
            String name,
            String address,
            String phone,
            Boolean isActive) {
    }

    public record UpdateBranchRequest(
            @Size(max = 128, message = "Branch name must not exceed 128 characters")
            String name,
            String address,
            String phone,
            Boolean isActive,
            String reason) {
    }

    public record CreateDepartmentRequest(
            UUID branchId,
            @NotBlank(message = "Department code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Department code must be uppercase letters, digits, dash or underscore")
            String code,
            @NotBlank(message = "Department name is required")
            String name,
            UUID managerId,
            Boolean isActive) {
    }

    public record UpdateDepartmentRequest(
            UUID branchId,
            @Size(max = 128, message = "Department name must not exceed 128 characters")
            String name,
            UUID managerId,
            Boolean isActive,
            String reason) {
    }

    public record BranchResponse(
            UUID id,
            String code,
            String name,
            String address,
            String phone,
            boolean isActive) {
    }

    public record DepartmentResponse(
            UUID id,
            UUID branchId,
            String branchCode,
            String branchName,
            String code,
            String name,
            UUID managerId,
            boolean isActive) {
    }
}
