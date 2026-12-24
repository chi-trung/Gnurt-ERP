package com.gnurt.erp.modules.purchasing.infrastructure;

import com.gnurt.erp.modules.purchasing.domain.SupplierBill;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SupplierBillRepository extends JpaRepository<SupplierBill, UUID>,
        JpaSpecificationExecutor<SupplierBill> {

    @EntityGraph(attributePaths = "lines")
    @Query("select b from SupplierBill b where b.id = :id")
    Optional<SupplierBill> findWithLinesById(@Param("id") UUID id);

    @Query("""
            select b from SupplierBill b
            where b.status in (com.gnurt.erp.modules.purchasing.domain.BillStatus.POSTED,
                               com.gnurt.erp.modules.purchasing.domain.BillStatus.PARTIALLY_PAID)
            """)
    java.util.List<SupplierBill> findOpenBills();
}
