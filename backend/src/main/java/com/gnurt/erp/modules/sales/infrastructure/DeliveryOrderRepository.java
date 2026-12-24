package com.gnurt.erp.modules.sales.infrastructure;

import com.gnurt.erp.modules.sales.domain.DeliveryOrder;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface DeliveryOrderRepository extends JpaRepository<DeliveryOrder, UUID>,
        JpaSpecificationExecutor<DeliveryOrder> {

    @EntityGraph(attributePaths = "lines")
    @Query("select d from DeliveryOrder d where d.id = :id")
    Optional<DeliveryOrder> findWithLinesById(@Param("id") UUID id);
}
