package com.gnurt.erp.modules.inventory.infrastructure;

import com.gnurt.erp.modules.inventory.domain.StockAdjustment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StockAdjustmentRepository extends JpaRepository<StockAdjustment, UUID>,
        JpaSpecificationExecutor<StockAdjustment> {

    @EntityGraph(attributePaths = "lines")
    @Query("select a from StockAdjustment a where a.id = :id")
    Optional<StockAdjustment> findWithLinesById(@Param("id") UUID id);
}
