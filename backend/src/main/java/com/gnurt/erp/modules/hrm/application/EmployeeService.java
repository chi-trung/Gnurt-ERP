package com.gnurt.erp.modules.hrm.application;

import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.EmployeeResponse;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.SaveEmployeeRequest;
import com.gnurt.erp.modules.hrm.api.dto.HrmDtos.UpdateEmployeeRequest;
import com.gnurt.erp.modules.hrm.domain.Employee;
import com.gnurt.erp.modules.hrm.domain.EmploymentStatus;
import com.gnurt.erp.modules.hrm.infrastructure.EmployeeRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * HRM employee management (issue #15).
 */
@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final HrmDirectory directory;
    private final ApplicationEventPublisher events;

    public EmployeeService(EmployeeRepository employeeRepository, HrmDirectory directory,
                           ApplicationEventPublisher events) {
        this.employeeRepository = employeeRepository;
        this.directory = directory;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<EmployeeResponse> list(String search, EmploymentStatus status, Pageable pageable) {
        Specification<Employee> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("employeeCode")), pattern),
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern)));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<Employee> page = employeeRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse get(UUID id) {
        return toResponse(findEmployee(id));
    }

    @Transactional
    public EmployeeResponse create(SaveEmployeeRequest request) {
        String code = request.employeeCode().trim().toUpperCase(Locale.ROOT);
        if (employeeRepository.existsByEmployeeCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Employee code already exists: " + code);
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Employee email already exists: " + email);
        }
        Employee employee = new Employee(code, request.fullName().trim(), email);
        employee.update(null, null, request.phone(), request.departmentId(), request.branchId(),
                request.positionTitle(), request.hireDate(), request.baseSalary(),
                request.status(), request.userId());
        Employee saved = employeeRepository.save(employee);
        events.publishEvent(AuditLogEvent.of("EMPLOYEE_CREATE", "EMPLOYEE", saved.getId(),
                saved.getEmployeeCode(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public EmployeeResponse update(UUID id, UpdateEmployeeRequest request) {
        Employee employee = findEmployee(id);
        if (request.email() != null && !request.email().equalsIgnoreCase(employee.getEmail())) {
            String email = request.email().trim().toLowerCase(Locale.ROOT);
            if (employeeRepository.existsByEmailIgnoreCase(email)) {
                throw new AppException(ErrorCode.DUPLICATE_RESOURCE, "Employee email already exists: " + email);
            }
            employee.update(null, email, null, null, null, null, null, null, null, null);
        }
        employee.update(request.fullName() == null ? null : request.fullName().trim(), null,
                request.phone(), request.departmentId(), request.branchId(), request.positionTitle(),
                request.hireDate(), request.baseSalary(), request.status(), request.userId());
        employeeRepository.saveAndFlush(employee);
        events.publishEvent(AuditLogEvent.of("EMPLOYEE_UPDATE", "EMPLOYEE", employee.getId(),
                employee.getEmployeeCode(), null, snapshot(employee)));
        return toResponse(employee);
    }

    @Transactional
    public EmployeeResponse changeStatus(UUID id, EmploymentStatus status) {
        Employee employee = findEmployee(id);
        employee.changeStatus(status);
        employeeRepository.saveAndFlush(employee);
        events.publishEvent(AuditLogEvent.of("EMPLOYEE_STATUS_CHANGE", "EMPLOYEE", employee.getId(),
                employee.getEmployeeCode(), null, snapshot(employee)));
        return toResponse(employee);
    }

    Employee findEmployee(UUID id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Employee not found: " + id));
    }

    EmployeeResponse toResponse(Employee employee) {
        return toResponse(employee, directory.departments(), directory.branches());
    }

    EmployeeResponse toResponse(Employee employee, Map<UUID, com.gnurt.erp.modules.identity.api.dto.OrgDtos.DepartmentResponse> departments,
                                Map<UUID, com.gnurt.erp.modules.identity.api.dto.OrgDtos.BranchResponse> branches) {
        var department = employee.getDepartmentId() == null ? null : departments.get(employee.getDepartmentId());
        var branch = employee.getBranchId() == null ? null : branches.get(employee.getBranchId());
        return new EmployeeResponse(employee.getId(), employee.getEmployeeCode(), employee.getUserId(),
                employee.getFullName(), employee.getEmail(), employee.getPhone(),
                employee.getDepartmentId(), department != null ? department.name() : null,
                employee.getBranchId(), branch != null ? branch.code() : null,
                employee.getPositionTitle(), employee.getHireDate(), employee.getBaseSalary(),
                employee.getStatus().name(), employee.getVersion());
    }

    private Map<String, Object> snapshot(Employee employee) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("employeeCode", employee.getEmployeeCode());
        snapshot.put("fullName", employee.getFullName());
        snapshot.put("email", employee.getEmail());
        snapshot.put("status", employee.getStatus().name());
        snapshot.put("baseSalary", employee.getBaseSalary().toPlainString());
        return snapshot;
    }
}
