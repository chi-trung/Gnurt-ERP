package com.gnurt.erp.modules.accounting.infrastructure;

import com.gnurt.erp.modules.accounting.domain.BankStatementLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface BankStatementLineRepository extends JpaRepository<BankStatementLine, UUID> {

    List<BankStatementLine> findByStatementIdOrderByTxDateAscIdAsc(UUID statementId);

    long countByStatementIdAndMatchStatusIn(UUID statementId, Collection<String> statuses);
}
