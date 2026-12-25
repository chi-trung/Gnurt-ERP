package com.gnurt.erp.modules.purchasing.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Payloads for /api/v1/purchasing/bills (docs/design/issue-25-grn-supplier-bill-api.md).
 */
public final class BillDtos {

    private BillDtos() {
    }

    public record BillLineRequest(
            UUID productId,
            @NotBlank(message = "Description is required") @Size(max = 255) String description,
            @NotNull(message = "Quantity is required")
            @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero") BigDecimal qty,
            @NotNull(message = "Unit price is required")
            @DecimalMin(value = "0", message = "Unit price must be >= 0") BigDecimal unitPrice,
            @DecimalMin(value = "0", message = "Tax rate must be >= 0")
            @DecimalMax(value = "100", message = "Tax rate must be <= 100") BigDecimal taxRate) {
    }

    public record SaveBillRequest(
            @Size(max = 64) String supplierInvoiceRef,
            @NotNull(message = "Supplier is required") UUID supplierId,
            UUID poId,
            UUID grnId,
            @NotNull(message = "Bill date is required") LocalDate billDate,
            @NotNull(message = "Due date is required") LocalDate dueDate,
            @NotEmpty(message = "At least one bill line is required")
            List<@Valid BillLineRequest> lines,
            Long version) {
    }

    public record BillLineResponse(
            UUID id,
            UUID productId,
            String description,
            BigDecimal qty,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            BigDecimal lineTotal) {
    }

    public record BillResponse(
            UUID id,
            String billNo,
            String supplierInvoiceRef,
            UUID supplierId,
            String supplierName,
            UUID poId,
            String poNo,
            UUID grnId,
            LocalDate billDate,
            LocalDate dueDate,
            String status,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            UUID journalEntryId,
            String matchStatus,
            long version,
            List<BillLineResponse> lines) {
    }

    // ---------------------------------------------------------------- 3-way matching (#101)

    public record PostBillRequest(
            Boolean overrideMismatch,
            @Size(max = 500) String overrideReason) {
    }

    public record ThreeWayMatchLineResponse(
            int lineNo,
            UUID productId,
            String sku,
            String productName,
            BigDecimal poQty,
            BigDecimal poUnitPrice,
            BigDecimal grnReceivedQty,
            BigDecimal previouslyBilledQty,
            BigDecimal billQty,
            BigDecimal billUnitPrice,
            BigDecimal qtyVariance,
            BigDecimal priceVariancePct,
            String lineStatus) {
    }

    public record ThreeWayMatchResponse(
            UUID billId,
            String billNo,
            String poNo,
            BigDecimal tolerancePct,
            String overallStatus,
            List<ThreeWayMatchLineResponse> lines) {
    }
}
