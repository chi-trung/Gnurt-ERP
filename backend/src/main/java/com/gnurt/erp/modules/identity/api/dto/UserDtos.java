package com.gnurt.erp.modules.identity.api.dto;

import com.gnurt.erp.modules.identity.domain.UserStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Request / response payloads for /api/v1/identity/users
 * (docs/design/issue-20-rbac-management-api.md).
 */
public final class UserDtos {

    private UserDtos() {
    }

    public record CreateUserRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Email must be a valid address")
            String email,
            @NotBlank(message = "Password is required")
            @Size(min = 8, message = "Password must be at least 8 characters")
            String password,
            @NotBlank(message = "Full name is required")
            String fullName,
            String phone,
            UUID branchId,
            UUID departmentId,
            @NotEmpty(message = "At least one role must be assigned")
            Set<String> roleCodes) {
    }

    public record UpdateUserRequest(
            @NotBlank(message = "Full name is required")
            String fullName,
            String phone,
            UUID branchId,
            UUID departmentId,
            @NotEmpty(message = "At least one role must be assigned")
            Set<String> roleCodes) {
    }

    public record UpdateUserStatusRequest(
            @NotNull(message = "Status is required")
            UserStatus status) {
    }

    public record UserResponse(
            UUID id,
            String email,
            String fullName,
            String phone,
            UUID branchId,
            String branchCode,
            UUID departmentId,
            String status,
            Instant lastLoginAt,
            Set<String> roles,
            Set<String> permissions,
            Instant createdAt,
            Instant updatedAt) {
    }
}
