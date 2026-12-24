package com.gnurt.erp.modules.identity.api;

import com.gnurt.erp.modules.identity.api.dto.RoleDtos.CreateRoleRequest;
import com.gnurt.erp.modules.identity.api.dto.RoleDtos.PermissionResponse;
import com.gnurt.erp.modules.identity.api.dto.RoleDtos.RoleResponse;
import com.gnurt.erp.modules.identity.api.dto.RoleDtos.UpdateRolePermissionsRequest;
import com.gnurt.erp.modules.identity.api.dto.RoleDtos.UpdateRoleRequest;
import com.gnurt.erp.modules.identity.application.RoleService;
import com.gnurt.erp.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/identity")
@PreAuthorize("hasAuthority('identity:role:manage')")
@Tag(name = "Identity - Roles & Permissions", description = "RBAC role and permission matrix management")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping("/roles")
    @Operation(summary = "List all roles with their permission codes and user counts")
    public ApiResponse<List<RoleResponse>> listRoles() {
        return ApiResponse.ok(roleService.list());
    }

    @PostMapping("/roles")
    @Operation(summary = "Create a custom role")
    public ResponseEntity<ApiResponse<RoleResponse>> createRole(@Valid @RequestBody CreateRoleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(roleService.create(request), "Created"));
    }

    @PutMapping("/roles/{id}")
    @Operation(summary = "Update a non-system role")
    public ApiResponse<RoleResponse> updateRole(@PathVariable UUID id, @Valid @RequestBody UpdateRoleRequest request) {
        return ApiResponse.ok(roleService.update(id, request));
    }

    @PutMapping("/roles/{id}/permissions")
    @Operation(summary = "Replace the permission set granted to a role")
    public ApiResponse<RoleResponse> updatePermissions(@PathVariable UUID id,
                                                       @Valid @RequestBody UpdateRolePermissionsRequest request) {
        return ApiResponse.ok(roleService.updatePermissions(id, request));
    }

    @GetMapping("/permissions")
    @Operation(summary = "List all granular permissions, optionally filtered by module")
    public ApiResponse<List<PermissionResponse>> listPermissions(@RequestParam(required = false) String module) {
        return ApiResponse.ok(roleService.listPermissions(module));
    }
}
