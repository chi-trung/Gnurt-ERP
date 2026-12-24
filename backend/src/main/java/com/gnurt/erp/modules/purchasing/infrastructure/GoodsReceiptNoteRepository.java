package com.gnurt.erp.modules.purchasing.infrastructure;

import com.gnurt.erp.modules.purchasing.domain.GoodsReceiptNote;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface GoodsReceiptNoteRepository extends JpaRepository<GoodsReceiptNote, UUID>,
        JpaSpecificationExecutor<GoodsReceiptNote> {

    @EntityGraph(attributePaths = "lines")
    @Query("select g from GoodsReceiptNote g where g.id = :id")
    Optional<GoodsReceiptNote> findWithLinesById(@Param("id") UUID id);
}
