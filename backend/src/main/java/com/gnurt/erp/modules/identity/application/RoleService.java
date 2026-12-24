package com.gnurt.erp.modules.identity.application;

import com.gnurt.erp.modules.identity.api.dto.RoleDtos.CreateRoleRequest;
import com.gnurt.erp.modules.identity.api.dto.RoleDtos.PermissionResponse;
import com.gnurt.erp.modules.identity.api.dto.RoleDtos.RoleResponse;
import com.gnurt.erp.modules.identity.api.dto.RoleDtos.UpdateRolePermissionsRequest;
import com.gnurt.erp.modules.identity.api.dto.RoleDtos.UpdateRoleRequest;
import com.gnurt.erp.modules.identity.application.mapper.RoleMapper;
import com.gnurt.erp.modules.identity.domain.Permission;
import com.gnurt.erp.modules.identity.domain.Role;
import com.gnurt.erp.modules.identity.infrastructure.PermissionRepository;
import com.gnurt.erp.modules.identity.infrastructure.RoleRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * RBAC role & permission matrix management (docs/design/issue-20-rbac-management-api.md).
 */
@Service
public class RoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final RoleMapper roleMapper;
    private final ApplicationEventPublisher events;

    public RoleService(RoleRepository roleRepository,
                       PermissionRepository permissionRepository,
                       RoleMapper roleMapper,
                       ApplicationEventPublisher events) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.roleMapper = roleMapper;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> list() {
        return roleRepository.findAllByOrderByCodeAsc().stream()
                .map(role -> roleMapper.toResponse(role, roleRepository.countUsersByRoleId(role.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PermissionResponse> listPermissions(String module) {
        List<Permission> permissions = (module == null || module.isBlank())
                ? permissionRepository.findAllByOrderByModuleAscCodeAsc()
                : permissionRepository.findByModuleOrderByCodeAsc(module.trim().toLowerCase(Locale.ROOT));
        return permissions.stream().map(roleMapper::toResponse).toList();
    }

    @Transactional
    public RoleResponse create(CreateRoleRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (roleRepository.existsByCode(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Role code already exists: " + code);
        }
        Role role = new Role(code, request.name().trim(), request.description(), false);
        role.replacePermissions(resolvePermissions(request.permissionCodes()));

        Role saved = roleRepository.save(role);
        events.publishEvent(AuditLogEvent.of("ROLE_CREATE", "ROLE", saved.getId(), saved.getCode(),
                null, snapshot(saved)));
        return roleMapper.toResponse(saved, 0L);
    }

    @Transactional
    public RoleResponse update(UUID id, UpdateRoleRequest request) {
        Role role = findRole(id);
        if (role.isSystem()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION, "System roles cannot be renamed");
        }
        Map<String, Object> before = snapshot(role);
        role.updateDetails(request.name().trim(), request.description());
        Map<String, Object> after = snapshot(role);
        events.publishEvent(AuditLogEvent.of("ROLE_UPDATE", "ROLE", role.getId(), role.getCode(), before, after));
        return roleMapper.toResponse(role, roleRepository.countUsersByRoleId(role.getId()));
    }

    @Transactional
    public RoleResponse updatePermissions(UUID id, UpdateRolePermissionsRequest request) {
        Role role = findRole(id);
        Map<String, Object> before = snapshot(role);
        role.replacePermissions(resolvePermissions(request.permissionCodes()));
        Map<String, Object> after = snapshot(role);
        events.publishEvent(AuditLogEvent.of("ROLE_PERMISSIONS_UPDATE", "ROLE", role.getId(), role.getCode(),
                before, after));
        return roleMapper.toResponse(role, roleRepository.countUsersByRoleId(role.getId()));
    }

    private Role findRole(UUID id) {
        return roleRepository.findWithPermissionsById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Role not found: " + id));
    }

    private Set<Permission> resolvePermissions(Set<String> permissionCodes) {
        if (permissionCodes == null || permissionCodes.isEmpty()) {
            return Set.of();
        }
        Set<String> wanted = permissionCodes.stream()
                .filter(code -> code != null && !code.isBlank())
                .map(code -> code.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<Permission> found = permissionRepository.findByCodeIn(wanted);
        Set<String> foundCodes = found.stream().map(Permission::getCode).collect(Collectors.toSet());
        List<String> missing = wanted.stream().filter(code -> !foundCodes.contains(code)).toList();
        if (!missing.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Unknown permission code(s): " + String.join(", ", missing),
                    List.of(new AppException.FieldIssue("permissionCodes", "Unknown: " + String.join(", ", missing))));
        }
        return new LinkedHashSet<>(found);
    }

    private Map<String, Object> snapshot(Role role) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", role.getCode());
        snapshot.put("name", role.getName());
        snapshot.put("description", role.getDescription());
        snapshot.put("permissionCodes", role.getPermissions().stream()
                .map(Permission::getCode)
                .collect(Collectors.toCollection(TreeSet::new)));
        return snapshot;
    }
}
