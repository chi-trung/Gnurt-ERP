package com.gnurt.erp.modules.identity.infrastructure;

import com.gnurt.erp.modules.identity.domain.Department;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DepartmentRepository extends JpaRepository<Department, UUID> {

    Optional<Department> findByCode(String code);

    boolean existsByCodeIgnoreCase(String code);

    @EntityGraph(attributePaths = "branch")
    List<Department> findAllByOrderByCodeAsc();

    @EntityGraph(attributePaths = "branch")
    Optional<Department> findWithBranchById(UUID id);
}
