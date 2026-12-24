package com.gnurt.erp.modules.inventory.infrastructure;

import com.gnurt.erp.modules.inventory.domain.StockTransfer;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StockTransferRepository extends JpaRepository<StockTransfer, UUID>,
        JpaSpecificationExecutor<StockTransfer> {

    @EntityGraph(attributePaths = "lines")
    @Query("select t from StockTransfer t where t.id = :id")
    Optional<StockTransfer> findWithLinesById(@Param("id") UUID id);
}
