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

    /** Chart of Accounts lookup by id (used by accounting for report rendering). */
    Map<UUID, com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.AccountInfo> findAccounts(
            Collection<UUID> accountIds);

    /** Resolves account codes (e.g. "1200") to ids; missing codes are reported as an error. */
    Map<String, UUID> findAccountIdsByCodes(Collection<String> accountCodes);

    Optional<com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo> findCustomer(UUID customerId);

    Map<UUID, com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo> findCustomers(
            Collection<UUID> customerIds);

    Optional<com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo> findSupplier(UUID supplierId);

    Map<UUID, com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo> findSuppliers(
            Collection<UUID> supplierIds);

    /** Company-wide 3-way matching price tolerance percentage (issue #101, default 2.0000). */
    java.math.BigDecimal threeWayPriceTolerancePct();

    /** Customer price tier for B2B price list resolution (issue #103), default RETAIL. */
    java.util.Optional<String> findCustomerPriceTier(UUID customerId);
}
