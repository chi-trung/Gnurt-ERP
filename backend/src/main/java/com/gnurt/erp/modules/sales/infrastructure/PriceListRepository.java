package com.gnurt.erp.modules.sales.infrastructure;

import com.gnurt.erp.modules.sales.domain.PriceList;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PriceListRepository extends JpaRepository<PriceList, UUID>, JpaSpecificationExecutor<PriceList> {

    boolean existsByCode(String code);

    @EntityGraph(attributePaths = "rules")
    @Query("select p from PriceList p where p.id = :id")
    Optional<PriceList> findWithRulesById(@Param("id") UUID id);

    @EntityGraph(attributePaths = "rules")
    @Query("""
            select p from PriceList p
            where p.active = true and p.tier = :tier
              and p.effectiveFrom <= :asOf
              and (p.effectiveTo is null or p.effectiveTo >= :asOf)
            order by p.effectiveFrom desc, p.code asc
            """)
    List<PriceList> findEffectiveByTier(@Param("tier") String tier, @Param("asOf") LocalDate asOf);
}
