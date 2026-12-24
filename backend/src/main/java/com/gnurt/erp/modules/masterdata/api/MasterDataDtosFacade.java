package com.gnurt.erp.modules.masterdata.api;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Lightweight read-only views exposed by the master data module to other modules
 * (AGENTS.md §1 cross-module boundary — no entity/repository imports across modules).
 */
public final class MasterDataDtosFacade {

    private MasterDataDtosFacade() {
    }

    public record ProductInfo(
            UUID id,
            String sku,
            String name,
            String uomCode,
            BigDecimal minStockLevel,
            boolean active) {
    }

    public record WarehouseInfo(
            UUID id,
            UUID branchId,
            String code,
            String name,
            boolean active) {
    }

    public record CustomerInfo(
            UUID id,
            String code,
            String name,
            BigDecimal creditLimit,
            int paymentTermsDays,
            boolean active) {
    }

    public record SupplierInfo(
            UUID id,
            String code,
            String name,
            boolean active) {
    }

    public record AccountInfo(
            UUID id,
            String code,
            String name,
            String accountType,
            boolean active) {
    }
}
