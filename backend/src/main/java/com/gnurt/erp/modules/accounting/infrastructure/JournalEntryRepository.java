package com.gnurt.erp.modules.accounting.infrastructure;

import com.gnurt.erp.modules.accounting.domain.JournalEntry;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, UUID>,
        JpaSpecificationExecutor<JournalEntry> {

    @EntityGraph(attributePaths = "lines")
    @Query("select e from JournalEntry e where e.id = :id")
    Optional<JournalEntry> findWithLinesById(@Param("id") UUID id);
}
