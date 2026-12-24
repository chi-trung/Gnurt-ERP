package com.gnurt.erp.modules.identity.application.seed;

import com.gnurt.erp.modules.identity.application.seed.IdentitySeedData.PermissionSeed;
import com.gnurt.erp.modules.identity.application.seed.IdentitySeedData.RoleSeed;
import com.gnurt.erp.modules.identity.application.seed.IdentitySeedData.UserSeed;
import com.gnurt.erp.modules.identity.domain.Branch;
import com.gnurt.erp.modules.identity.domain.Permission;
import com.gnurt.erp.modules.identity.domain.Role;
import com.gnurt.erp.modules.identity.domain.User;
import com.gnurt.erp.modules.identity.infrastructure.BranchRepository;
import com.gnurt.erp.modules.identity.infrastructure.PermissionRepository;
import com.gnurt.erp.modules.identity.infrastructure.RoleRepository;
import com.gnurt.erp.modules.identity.infrastructure.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Idempotent Phase 1 seed: 2 branches, the 7 system roles, the full RBAC permission matrix
 * and the demo accounts from README.md. Re-running converges to the same state without
 * overwriting user passwords (docs/design/issue-20-rbac-management-api.md §2).
 */
@Component
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
public class IdentitySeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IdentitySeeder.class);

    private final BranchRepository branchRepository;
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public IdentitySeeder(BranchRepository branchRepository,
                          RoleRepository roleRepository,
                          PermissionRepository permissionRepository,
                          UserRepository userRepository,
                          PasswordEncoder passwordEncoder) {
        this.branchRepository = branchRepository;
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seed();
    }

    @Transactional
    public void seed() {
        seedBranches();
        Map<String, Permission> permissions = seedPermissions();
        Map<String, Role> roles = seedRoles(permissions);
        seedUsers(roles);
    }

    private void seedBranches() {
        createBranchIfMissing(IdentitySeedData.BRANCH_HCM, "Ho Chi Minh City Branch",
                "Tan Binh District, Ho Chi Minh City", "+84-28-3944-0001");
        createBranchIfMissing(IdentitySeedData.BRANCH_HN, "Hanoi Branch",
                "Cau Giay District, Hanoi", "+84-24-3795-0001");
    }

    private void createBranchIfMissing(String code, String name, String address, String phone) {
        if (branchRepository.findByCode(code).isEmpty()) {
            branchRepository.save(new Branch(code, name, address, phone));
        }
    }

    private Map<String, Permission> seedPermissions() {
        for (PermissionSeed seed : IdentitySeedData.PERMISSIONS) {
            if (!permissionRepository.existsByCode(seed.code())) {
                permissionRepository.save(new Permission(seed.code(), seed.module(), seed.description()));
            }
        }
        return permissionRepository.findAllByOrderByModuleAscCodeAsc().stream()
                .collect(Collectors.toMap(Permission::getCode, permission -> permission));
    }

    private Map<String, Role> seedRoles(Map<String, Permission> permissions) {
        Map<String, Role> seeded = new HashMap<>();
        for (RoleSeed seed : IdentitySeedData.ROLES) {
            Role role = roleRepository.findWithPermissionsByCode(seed.code())
                    .orElseGet(() -> roleRepository.save(
                            new Role(seed.code(), seed.name(), seed.description(), true)));

            Set<String> wantedCodes = IdentitySeedData.ROLE_PERMISSIONS.getOrDefault(seed.code(), Set.of());
            Set<Permission> wanted = wantedCodes.stream()
                    .map(permissions::get)
                    .filter(java.util.Objects::nonNull)
                    .collect(Collectors.toCollection(LinkedHashSet::new));

            Set<String> currentCodes = role.getPermissions().stream()
                    .map(Permission::getCode)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (!currentCodes.equals(wantedCodes)) {
                role.replacePermissions(wanted);
                roleRepository.save(role);
            }
            seeded.put(seed.code(), role);
        }
        return seeded;
    }

    private void seedUsers(Map<String, Role> roles) {
        Branch hcm = branchRepository.findByCode(IdentitySeedData.BRANCH_HCM).orElse(null);
        for (UserSeed seed : IdentitySeedData.DEMO_USERS) {
            if (userRepository.existsByEmailIgnoreCase(seed.email())) {
                continue;
            }
            Role role = roles.get(seed.roleCode());
            User user = new User(seed.email(), passwordEncoder.encode(seed.password()), seed.fullName(),
                    null, hcm, null);
            Set<Role> assigned = new LinkedHashSet<>();
            if (role != null) {
                assigned.add(role);
            }
            user.replaceRoles(assigned);
            userRepository.save(user);
            log.info("Seeded demo account {}", seed.email());
        }
    }
}
