package com.gnurt.erp.modules.accounting.infrastructure;

import com.gnurt.erp.modules.accounting.domain.BankStatement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BankStatementRepository extends JpaRepository<BankStatement, UUID> {

    List<BankStatement> findAllByOrderByImportedAtDesc();
}
