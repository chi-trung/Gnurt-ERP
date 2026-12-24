package com.gnurt.erp.shared.sequence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface DocumentSequenceRepository extends JpaRepository<DocumentSequence, UUID> {

    /**
     * Ensures the counter row exists without failing on concurrent first-use inserts.
     */
    @Modifying
    @Query(value = """
            INSERT INTO document_sequences (id, doc_type, prefix, fiscal_year, next_value, created_at, updated_at)
            VALUES (gen_random_uuid(), :docType, :prefix, :fiscalYear, 1, now(), now())
            ON CONFLICT (doc_type, fiscal_year) DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(@Param("docType") String docType,
                        @Param("prefix") String prefix,
                        @Param("fiscalYear") int fiscalYear);

    /**
     * SELECT ... FOR UPDATE on the counter row: serialises concurrent callers so
     * numbers stay unique and gap-free per (doc_type, fiscal_year).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select s from DocumentSequence s
            where s.docType = :docType and s.fiscalYear = :fiscalYear
            """)
    Optional<DocumentSequence> findForUpdate(@Param("docType") String docType,
                                             @Param("fiscalYear") int fiscalYear);
}
