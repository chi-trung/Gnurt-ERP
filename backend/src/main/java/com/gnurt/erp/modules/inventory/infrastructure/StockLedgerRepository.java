package com.gnurt.erp.modules.inventory.infrastructure;

import com.gnurt.erp.modules.inventory.domain.StockLedger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

/**
 * Append-only ledger access: only save + read operations are used anywhere.
 */
public interface StockLedgerRepository extends JpaRepository<StockLedger, UUID>,
        JpaSpecificationExecutor<StockLedger> {
}
