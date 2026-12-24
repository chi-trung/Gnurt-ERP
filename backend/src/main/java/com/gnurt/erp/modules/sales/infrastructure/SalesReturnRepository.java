package com.gnurt.erp.modules.sales.infrastructure;

import com.gnurt.erp.modules.sales.domain.SalesReturn;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SalesReturnRepository extends JpaRepository<SalesReturn, UUID>,
        JpaSpecificationExecutor<SalesReturn> {

    @EntityGraph(attributePaths = "lines")
    @Query("select r from SalesReturn r where r.id = :id")
    Optional<SalesReturn> findWithLinesById(@Param("id") UUID id);
}
