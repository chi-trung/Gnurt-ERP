package com.gnurt.erp.modules.purchasing.infrastructure;

import com.gnurt.erp.modules.purchasing.domain.PurchaseRequisition;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PurchaseRequisitionRepository extends JpaRepository<PurchaseRequisition, UUID>,
        JpaSpecificationExecutor<PurchaseRequisition> {

    @EntityGraph(attributePaths = "lines")
    @Query("select r from PurchaseRequisition r where r.id = :id")
    Optional<PurchaseRequisition> findWithLinesById(@Param("id") UUID id);
}
