package com.gnurt.erp.modules.masterdata.api;

import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Public boundary of the master data module consumed by inventory, purchasing and sales.
 */
public interface MasterDataFacade {

    Optional<ProductInfo> findProduct(UUID productId);

    Map<UUID, ProductInfo> findProducts(Collection<UUID> productIds);

    Optional<WarehouseInfo> findWarehouse(UUID warehouseId);

    Map<UUID, WarehouseInfo> findWarehouses(Collection<UUID> warehouseIds);

    /** Ids of products whose SKU or name contains the given term (for list search filters). */
    java.util.Set<UUID> findProductIdsMatching(String term);
}
