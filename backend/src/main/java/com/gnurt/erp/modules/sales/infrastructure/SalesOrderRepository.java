package com.gnurt.erp.modules.sales.infrastructure;

import com.gnurt.erp.modules.sales.domain.SalesOrder;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, UUID>, JpaSpecificationExecutor<SalesOrder> {

    @EntityGraph(attributePaths = "lines")
    @Query("select o from SalesOrder o where o.id = :id")
    Optional<SalesOrder> findWithLinesById(@Param("id") UUID id);
}
