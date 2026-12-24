package com.gnurt.erp.modules.accounting.infrastructure;

import com.gnurt.erp.modules.accounting.domain.Payment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID>, JpaSpecificationExecutor<Payment> {

    @EntityGraph(attributePaths = "allocations")
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findWithAllocationsById(@Param("id") UUID id);
}
