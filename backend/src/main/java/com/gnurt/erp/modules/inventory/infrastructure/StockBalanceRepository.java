package com.gnurt.erp.modules.inventory.infrastructure;

import com.gnurt.erp.modules.inventory.domain.StockBalance;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockBalanceRepository extends JpaRepository<StockBalance, UUID>,
        JpaSpecificationExecutor<StockBalance> {

    Optional<StockBalance> findByWarehouseIdAndProductId(UUID warehouseId, UUID productId);

    @Modifying
    @Query(value = """
            INSERT INTO stock_balances (id, warehouse_id, product_id, on_hand_qty, reserved_qty,
                                        moving_avg_cost, version, created_at, updated_at)
            VALUES (gen_random_uuid(), :warehouseId, :productId, 0, 0, 0, 0, now(), now())
            ON CONFLICT (warehouse_id, product_id) DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(@Param("warehouseId") UUID warehouseId, @Param("productId") UUID productId);

    /** SELECT ... FOR UPDATE for a single (warehouse, product) row. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b from StockBalance b
            where b.warehouseId = :warehouseId and b.productId = :productId
            """)
    Optional<StockBalance> findForUpdate(@Param("warehouseId") UUID warehouseId,
                                         @Param("productId") UUID productId);

    /**
     * Locks several balance rows in a deterministic order (warehouse_id ASC, product_id ASC)
     * so concurrent multi-line operations can never deadlock (AGENTS.md §2.7).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b from StockBalance b
            where b.warehouseId in :warehouseIds and b.productId in :productIds
            order by b.warehouseId asc, b.productId asc
            """)
    List<StockBalance> lockAllInOrder(@Param("warehouseIds") Collection<UUID> warehouseIds,
                                      @Param("productIds") Collection<UUID> productIds);
}
