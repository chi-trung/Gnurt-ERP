package com.gnurt.erp.modules.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;

/**
 * Request / response payloads for /api/v1/identity/roles and /permissions
 * (docs/design/issue-20-rbac-management-api.md).
 */
public final class RoleDtos {

    private RoleDtos() {
    }

    public record CreateRoleRequest(
            @NotBlank(message = "Role code is required")
            @Pattern(regexp = "^[A-Z][A-Z0-9_]*$", message = "Role code must be uppercase letters, digits or underscore")
            String code,
            @NotBlank(message = "Role name is required")
            String name,
            String description,
            Set<String> permissionCodes) {
    }

    public record UpdateRoleRequest(
            @NotBlank(message = "Role name is required")
            @Size(max = 128, message = "Role name must not exceed 128 characters")
            String name,
            String description) {
    }

    public record UpdateRolePermissionsRequest(Set<String> permissionCodes) {
    }

    public record RoleResponse(
            UUID id,
            String code,
            String name,
            String description,
            boolean isSystem,
            Set<String> permissionCodes,
            long userCount) {
    }

    public record PermissionResponse(
            UUID id,
            String code,
            String module,
            String description) {
    }
}
