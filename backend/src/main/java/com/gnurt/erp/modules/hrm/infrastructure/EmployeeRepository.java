package com.gnurt.erp.modules.hrm.infrastructure;

import com.gnurt.erp.modules.hrm.domain.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID>, JpaSpecificationExecutor<Employee> {

    boolean existsByEmployeeCodeIgnoreCase(String employeeCode);

    boolean existsByEmailIgnoreCase(String email);

    Optional<Employee> findByIdAndStatus(UUID id, com.gnurt.erp.modules.hrm.domain.EmploymentStatus status);

    List<Employee> findByStatusOrderByEmployeeCodeAsc(com.gnurt.erp.modules.hrm.domain.EmploymentStatus status);
}
