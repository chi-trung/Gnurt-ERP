package com.gnurt.erp.modules.approvals.infrastructure;

import com.gnurt.erp.modules.approvals.domain.ApprovalInstance;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApprovalInstanceRepository extends JpaRepository<ApprovalInstance, UUID> {

    @EntityGraph(attributePaths = "steps")
    @Query("select i from ApprovalInstance i where i.id = :id")
    Optional<ApprovalInstance> findWithStepsById(@Param("id") UUID id);

    @EntityGraph(attributePaths = "steps")
    @Query("select i from ApprovalInstance i order by i.createdAt desc")
    List<ApprovalInstance> findAllWithSteps();

    @EntityGraph(attributePaths = "steps")
    @Query("""
            select i from ApprovalInstance i
            where (:docType is null or i.docType = :docType)
              and (:docId is null or i.docId = :docId)
            order by i.createdAt desc
            """)
    List<ApprovalInstance> searchWithSteps(@Param("docType") String docType,
                                           @Param("docId") UUID docId);

    @EntityGraph(attributePaths = "steps")
    @Query("""
            select i from ApprovalInstance i
            where i.docType = :docType and i.docId = :docId and i.status = 'PENDING'
            order by i.createdAt desc
            """)
    List<ApprovalInstance> findPendingByDocument(@Param("docType") String docType,
                                                 @Param("docId") UUID docId);
}
