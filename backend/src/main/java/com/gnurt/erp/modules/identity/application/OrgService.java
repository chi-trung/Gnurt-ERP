package com.gnurt.erp.modules.identity.application;

import com.gnurt.erp.modules.identity.api.IdentityFacade;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.BranchResponse;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.CreateBranchRequest;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.CreateDepartmentRequest;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.DepartmentResponse;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.UpdateBranchRequest;
import com.gnurt.erp.modules.identity.api.dto.OrgDtos.UpdateDepartmentRequest;
import com.gnurt.erp.modules.identity.domain.Branch;
import com.gnurt.erp.modules.identity.domain.Department;
import com.gnurt.erp.modules.identity.infrastructure.BranchRepository;
import com.gnurt.erp.modules.identity.infrastructure.DepartmentRepository;
import com.gnurt.erp.modules.identity.infrastructure.UserRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Branch & department management exposed to the master data module through
 * {@link IdentityFacade} (docs/design/issue-5-masterdata-core-api.md).
 */
@Service
public class OrgService implements IdentityFacade {

    private final BranchRepository branchRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;

    public OrgService(BranchRepository branchRepository,
                      DepartmentRepository departmentRepository,
                      UserRepository userRepository,
                      ApplicationEventPublisher events) {
        this.branchRepository = branchRepository;
        this.departmentRepository = departmentRepository;
        this.userRepository = userRepository;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<BranchResponse> findBranch(UUID id) {
        return branchRepository.findById(id).map(this::toBranchResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<String> findUserFullName(UUID userId) {
        return userRepository.findById(userId).map(com.gnurt.erp.modules.identity.domain.User::getFullName);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BranchResponse> listBranches() {
        return branchRepository.findAllByOrderByCodeAsc().stream().map(this::toBranchResponse).toList();
    }

    @Override
    @Transactional
    public BranchResponse createBranch(CreateBranchRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (branchRepository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Branch code already exists: " + code);
        }
        Branch branch = new Branch(code, request.name().trim(), request.address(), request.phone());
        if (request.isActive() != null && !request.isActive()) {
            branch.update(null, null, null, false);
        }
        Branch saved = branchRepository.save(branch);
        events.publishEvent(AuditLogEvent.of("BRANCH_CREATE", "BRANCH", saved.getId(), saved.getCode(),
                null, branchSnapshot(saved)));
        return toBranchResponse(saved);
    }

    @Override
    @Transactional
    public BranchResponse updateBranch(UUID id, UpdateBranchRequest request) {
        Branch branch = branchRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Branch not found: " + id));
        Map<String, Object> before = branchSnapshot(branch);
        branch.update(request.name() == null ? null : request.name().trim(),
                request.address(), request.phone(), request.isActive());
        Map<String, Object> after = branchSnapshot(branch);
        events.publishEvent(AuditLogEvent.of("BRANCH_UPDATE", "BRANCH", branch.getId(), branch.getCode(),
                before, after));
        return toBranchResponse(branch);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DepartmentResponse> listDepartments() {
        return departmentRepository.findAllByOrderByCodeAsc().stream().map(this::toDepartmentResponse).toList();
    }

    @Override
    @Transactional
    public DepartmentResponse createDepartment(CreateDepartmentRequest request) {
        if (request.branchId() == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Branch is required",
                    List.of(new AppException.FieldIssue("branchId", "Branch id is required")));
        }
        Branch branch = branchRepository.findById(request.branchId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Branch not found: " + request.branchId()));
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (departmentRepository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Department code already exists: " + code);
        }
        Department department = new Department(branch, code, request.name().trim());
        if (request.managerId() != null) {
            department.update(null, null, request.managerId(), null);
        }
        if (request.isActive() != null && !request.isActive()) {
            department.update(null, null, null, false);
        }
        Department saved = departmentRepository.save(department);
        events.publishEvent(AuditLogEvent.of("DEPARTMENT_CREATE", "DEPARTMENT", saved.getId(), saved.getCode(),
                null, departmentSnapshot(saved)));
        return toDepartmentResponse(saved);
    }

    @Override
    @Transactional
    public DepartmentResponse updateDepartment(UUID id, UpdateDepartmentRequest request) {
        Department department = departmentRepository.findWithBranchById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Department not found: " + id));
        Map<String, Object> before = departmentSnapshot(department);

        Branch branch = null;
        if (request.branchId() != null) {
            branch = branchRepository.findById(request.branchId())
                    .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                            "Branch not found: " + request.branchId()));
        }
        department.update(branch, request.name() == null ? null : request.name().trim(),
                request.managerId(), request.isActive());

        Map<String, Object> after = departmentSnapshot(department);
        events.publishEvent(AuditLogEvent.of("DEPARTMENT_UPDATE", "DEPARTMENT", department.getId(),
                department.getCode(), before, after));
        return toDepartmentResponse(department);
    }

    private BranchResponse toBranchResponse(Branch branch) {
        return new BranchResponse(branch.getId(), branch.getCode(), branch.getName(),
                branch.getAddress(), branch.getPhone(), branch.isActive());
    }

    private DepartmentResponse toDepartmentResponse(Department department) {
        Branch branch = department.getBranch();
        return new DepartmentResponse(department.getId(),
                branch != null ? branch.getId() : null,
                branch != null ? branch.getCode() : null,
                branch != null ? branch.getName() : null,
                department.getCode(), department.getName(), department.getManagerId(), department.isActive());
    }

    private Map<String, Object> branchSnapshot(Branch branch) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", branch.getCode());
        snapshot.put("name", branch.getName());
        snapshot.put("address", branch.getAddress());
        snapshot.put("phone", branch.getPhone());
        snapshot.put("isActive", branch.isActive());
        return snapshot;
    }

    private Map<String, Object> departmentSnapshot(Department department) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", department.getCode());
        snapshot.put("name", department.getName());
        snapshot.put("branchId", department.getBranch() != null ? department.getBranch().getId() : null);
        snapshot.put("managerId", department.getManagerId());
        snapshot.put("isActive", department.isActive());
        return snapshot;
    }
}
