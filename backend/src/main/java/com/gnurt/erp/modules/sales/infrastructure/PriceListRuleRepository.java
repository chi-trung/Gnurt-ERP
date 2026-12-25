package com.gnurt.erp.modules.sales.infrastructure;

import com.gnurt.erp.modules.sales.domain.PriceListRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface PriceListRuleRepository extends JpaRepository<PriceListRule, UUID> {

    /**
     * Active rules on other price lists of the same tier that price the same product at the same
     * quantity break - used for the effective-window overlap guard (issue #103).
     */
    @Query("""
            select r from PriceListRule r join fetch r.priceList p
            where p.active = true and p.tier = :tier
              and r.productId = :productId and r.minQty = :minQty
              and p.id <> :excludeListId
            """)
    List<PriceListRule> findConflicts(@Param("tier") String tier,
                                      @Param("productId") UUID productId,
                                      @Param("minQty") BigDecimal minQty,
                                      @Param("excludeListId") UUID excludeListId);
}
