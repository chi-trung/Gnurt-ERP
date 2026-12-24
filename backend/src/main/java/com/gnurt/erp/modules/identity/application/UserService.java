package com.gnurt.erp.modules.identity.application;

import com.gnurt.erp.modules.identity.api.dto.UserDtos.CreateUserRequest;
import com.gnurt.erp.modules.identity.api.dto.UserDtos.UpdateUserRequest;
import com.gnurt.erp.modules.identity.api.dto.UserDtos.UserResponse;
import com.gnurt.erp.modules.identity.application.mapper.UserMapper;
import com.gnurt.erp.modules.identity.domain.Branch;
import com.gnurt.erp.modules.identity.domain.Department;
import com.gnurt.erp.modules.identity.domain.Role;
import com.gnurt.erp.modules.identity.domain.User;
import com.gnurt.erp.modules.identity.domain.UserStatus;
import com.gnurt.erp.modules.identity.infrastructure.BranchRepository;
import com.gnurt.erp.modules.identity.infrastructure.DepartmentRepository;
import com.gnurt.erp.modules.identity.infrastructure.RefreshTokenRepository;
import com.gnurt.erp.modules.identity.infrastructure.RoleRepository;
import com.gnurt.erp.modules.identity.infrastructure.UserRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * RBAC user management (docs/design/issue-20-rbac-management-api.md).
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final BranchRepository branchRepository;
    private final DepartmentRepository departmentRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final ApplicationEventPublisher events;

    public UserService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       BranchRepository branchRepository,
                       DepartmentRepository departmentRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       UserMapper userMapper,
                       ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.branchRepository = branchRepository;
        this.departmentRepository = departmentRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.userMapper = userMapper;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(String search, UserStatus status, String roleCode, UUID branchId,
                                           Pageable pageable) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("fullName")), pattern)));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (roleCode != null && !roleCode.isBlank()) {
                var roleJoin = root.join("roles");
                predicates.add(cb.equal(roleJoin.get("code"), roleCode.trim().toUpperCase(Locale.ROOT)));
            }
            if (branchId != null) {
                predicates.add(cb.equal(root.get("branch").get("id"), branchId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<User> page = userRepository.findAll(spec, pageable);
        return PageResponse.of(page, userMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public UserResponse getById(UUID id) {
        return userMapper.toResponse(findUser(id));
    }

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Email already exists: " + email);
        }

        User user = new User(email, passwordEncoder.encode(request.password()), request.fullName().trim(),
                request.phone(), resolveBranch(request.branchId()), resolveDepartment(request.departmentId()));
        user.replaceRoles(resolveRoles(request.roleCodes()));

        User saved = userRepository.save(user);
        events.publishEvent(AuditLogEvent.of("USER_CREATE", "USER", saved.getId(), saved.getEmail(),
                null, snapshot(saved)));
        return userMapper.toResponse(saved);
    }

    @Transactional
    public UserResponse update(UUID id, UpdateUserRequest request) {
        User user = findUser(id);
        Map<String, Object> before = snapshot(user);

        user.updateProfile(request.fullName().trim(), request.phone(),
                resolveBranch(request.branchId()), resolveDepartment(request.departmentId()));
        user.replaceRoles(resolveRoles(request.roleCodes()));

        Map<String, Object> after = snapshot(user);
        events.publishEvent(AuditLogEvent.of("USER_UPDATE", "USER", user.getId(), user.getEmail(), before, after));
        return userMapper.toResponse(user);
    }

    @Transactional
    public UserResponse changeStatus(UUID id, UserStatus newStatus) {
        User user = findUser(id);
        UserStatus previous = user.getStatus();
        if (previous == newStatus) {
            return userMapper.toResponse(user);
        }

        user.changeStatus(newStatus);
        if (newStatus == UserStatus.LOCKED) {
            // Locking immediately signs the user out on every device.
            refreshTokenRepository.revokeAllActiveForUser(user.getId(), Instant.now());
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", previous.name());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", newStatus.name());
        events.publishEvent(AuditLogEvent.of("USER_STATUS_CHANGE", "USER", user.getId(), user.getEmail(),
                before, after));
        return userMapper.toResponse(user);
    }

    private User findUser(UUID id) {
        return userRepository.findWithRolesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "User not found: " + id));
    }

    private Set<Role> resolveRoles(Set<String> roleCodes) {
        if (roleCodes == null || roleCodes.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "At least one role must be assigned",
                    List.of(new AppException.FieldIssue("roleCodes", "At least one role is required")));
        }
        Set<String> wanted = roleCodes.stream()
                .filter(code -> code != null && !code.isBlank())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<Role> found = roleRepository.findAllWithPermissionsByCodeIn(wanted);
        Set<String> foundCodes = found.stream().map(Role::getCode).collect(Collectors.toSet());
        List<String> missing = wanted.stream().filter(code -> !foundCodes.contains(code)).toList();
        if (!missing.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Unknown role code(s): " + String.join(", ", missing),
                    List.of(new AppException.FieldIssue("roleCodes", "Unknown: " + String.join(", ", missing))));
        }
        return new LinkedHashSet<>(found);
    }

    private Branch resolveBranch(UUID branchId) {
        if (branchId == null) {
            return null;
        }
        return branchRepository.findById(branchId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Branch not found: " + branchId));
    }

    private Department resolveDepartment(UUID departmentId) {
        if (departmentId == null) {
            return null;
        }
        return departmentRepository.findById(departmentId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Department not found: " + departmentId));
    }

    private Map<String, Object> snapshot(User user) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("email", user.getEmail());
        snapshot.put("fullName", user.getFullName());
        snapshot.put("phone", user.getPhone());
        snapshot.put("status", user.getStatus().name());
        snapshot.put("roles", user.getRoleCodes());
        snapshot.put("branchId", user.getBranch() != null ? user.getBranch().getId() : null);
        snapshot.put("departmentId", user.getDepartment() != null ? user.getDepartment().getId() : null);
        return snapshot;
    }
}
