package com.gnurt.erp.modules.sales.infrastructure;

import com.gnurt.erp.modules.sales.domain.SalesInvoice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SalesInvoiceRepository extends JpaRepository<SalesInvoice, UUID>,
        JpaSpecificationExecutor<SalesInvoice> {

    @EntityGraph(attributePaths = "lines")
    @Query("select i from SalesInvoice i where i.id = :id")
    Optional<SalesInvoice> findWithLinesById(@Param("id") UUID id);

    @Query("""
            select i from SalesInvoice i
            where i.status in (com.gnurt.erp.modules.sales.domain.SalesInvoiceStatus.POSTED,
                               com.gnurt.erp.modules.sales.domain.SalesInvoiceStatus.PARTIALLY_PAID)
            """)
    java.util.List<SalesInvoice> findOpenInvoices();
}
