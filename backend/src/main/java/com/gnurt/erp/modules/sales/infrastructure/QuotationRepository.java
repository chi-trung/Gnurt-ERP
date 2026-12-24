package com.gnurt.erp.modules.sales.infrastructure;

import com.gnurt.erp.modules.sales.domain.Quotation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface QuotationRepository extends JpaRepository<Quotation, UUID>, JpaSpecificationExecutor<Quotation> {

    @EntityGraph(attributePaths = "lines")
    @Query("select q from Quotation q where q.id = :id")
    Optional<Quotation> findWithLinesById(@Param("id") UUID id);
}
