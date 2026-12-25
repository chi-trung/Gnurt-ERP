package com.gnurt.erp.modules.accounting.infrastructure;

import com.gnurt.erp.modules.accounting.domain.DepartmentBudget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface DepartmentBudgetRepository extends JpaRepository<DepartmentBudget, UUID>,
        JpaSpecificationExecutor<DepartmentBudget> {

    Optional<DepartmentBudget> findByFiscalPeriodIdAndDepartmentIdAndAccountId(UUID fiscalPeriodId,
                                                                               UUID departmentId,
                                                                               UUID accountId);
}
