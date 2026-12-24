package com.gnurt.erp.modules.identity.infrastructure;

import com.gnurt.erp.modules.identity.domain.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BranchRepository extends JpaRepository<Branch, UUID> {

    Optional<Branch> findByCode(String code);

    boolean existsByCodeIgnoreCase(String code);

    List<Branch> findAllByOrderByCodeAsc();
}
