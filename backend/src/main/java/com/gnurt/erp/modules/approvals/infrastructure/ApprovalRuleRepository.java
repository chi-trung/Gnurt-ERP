package com.gnurt.erp.modules.approvals.infrastructure;

import com.gnurt.erp.modules.approvals.domain.ApprovalRule;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApprovalRuleRepository extends JpaRepository<ApprovalRule, UUID> {

    @EntityGraph(attributePaths = "steps")
    @Query("select r from ApprovalRule r order by r.priority asc, r.code asc")
    List<ApprovalRule> findAllWithSteps();

    @EntityGraph(attributePaths = "steps")
    @Query("select r from ApprovalRule r where r.id = :id")
    Optional<ApprovalRule> findWithStepsById(@Param("id") UUID id);

    @EntityGraph(attributePaths = "steps")
    @Query("""
            select r from ApprovalRule r
            where r.docType = :docType and r.active = true
            order by r.priority asc, r.minAmount asc
            """)
    List<ApprovalRule> findActiveByDocType(@Param("docType") String docType);

    boolean existsByCode(String code);
}
