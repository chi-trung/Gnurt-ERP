package com.gnurt.erp.modules.sales.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Payloads for Delivery Orders, Sales Invoices and Sales Returns
 * (docs/design/issue-29-delivery-invoice-return-api.md).
 */
public final class SalesDocsDtos {

    private SalesDocsDtos() {
    }

    // ---------------------------------------------------------------- delivery orders

    public record DoLineRequest(
            @NotNull(message = "SO line is required") UUID soLineId,
            @NotNull(message = "Delivered quantity is required")
            @DecimalMin(value = "0.0001", message = "Delivered quantity must be greater than zero")
            BigDecimal deliveredQty) {
    }

    public record SaveDoRequest(
            @NotNull(message = "Sales order is required") UUID soId,
            @NotNull(message = "Delivery date is required") LocalDate deliveryDate,
            @Size(max = 255) String shippingAddress,
            @Size(max = 255) String notes,
            @NotEmpty(message = "At least one delivery line is required")
            List<@Valid DoLineRequest> lines) {
    }

    public record DoLineResponse(
            UUID id,
            UUID soLineId,
            UUID productId,
            String sku,
            String productName,
            BigDecimal deliveredQty,
            @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal unitCost) {
    }

    public record DeliveryOrderResponse(
            UUID id,
            String doNo,
            UUID soId,
            String soNo,
            UUID customerId,
            String customerName,
            UUID warehouseId,
            String warehouseCode,
            LocalDate deliveryDate,
            String status,
            String shippingAddress,
            String notes,
            UUID confirmedBy,
            Instant confirmedAt,
            long version,
            List<DoLineResponse> lines) {
    }

    // ---------------------------------------------------------------- sales invoices

    public record InvoiceLineRequest(
            UUID productId,
            @NotBlank(message = "Description is required") @Size(max = 255) String description,
            @NotNull(message = "Quantity is required")
            @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero") BigDecimal qty,
            @NotNull(message = "Unit price is required")
            @DecimalMin(value = "0", message = "Unit price must be >= 0") BigDecimal unitPrice,
            @DecimalMin(value = "0", message = "Discount rate must be >= 0")
            @DecimalMax(value = "100", message = "Discount rate must be <= 100") BigDecimal discountRate,
            @DecimalMin(value = "0", message = "Tax rate must be >= 0")
            @DecimalMax(value = "100", message = "Tax rate must be <= 100") BigDecimal taxRate) {
    }

    public record SaveInvoiceRequest(
            @NotNull(message = "Customer is required") UUID customerId,
            UUID soId,
            UUID doId,
            @NotNull(message = "Invoice date is required") LocalDate invoiceDate,
            @NotNull(message = "Due date is required") LocalDate dueDate,
            @NotEmpty(message = "At least one invoice line is required")
            List<@Valid InvoiceLineRequest> lines) {
    }

    public record InvoiceLineResponse(
            UUID id,
            UUID productId,
            String description,
            BigDecimal qty,
            BigDecimal unitPrice,
            BigDecimal discountRate,
            BigDecimal taxRate,
            BigDecimal lineTotal) {
    }

    public record SalesInvoiceResponse(
            UUID id,
            String invoiceNo,
            UUID customerId,
            String customerName,
            UUID soId,
            String soNo,
            UUID doId,
            LocalDate invoiceDate,
            LocalDate dueDate,
            String status,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            UUID journalEntryId,
            long version,
            List<InvoiceLineResponse> lines) {
    }

    // ---------------------------------------------------------------- sales returns

    public record ReturnLineRequest(
            @NotNull(message = "DO line is required") UUID doLineId,
            @NotNull(message = "Returned quantity is required")
            @DecimalMin(value = "0.0001", message = "Returned quantity must be greater than zero")
            BigDecimal returnedQty) {
    }

    public record SaveReturnRequest(
            @NotNull(message = "Delivery order is required") UUID doId,
            @NotNull(message = "Return date is required") LocalDate returnDate,
            @NotBlank(message = "A reason is required for a sales return") @Size(max = 255) String reason,
            @NotEmpty(message = "At least one return line is required")
            List<@Valid ReturnLineRequest> lines) {
    }

    public record ReturnLineResponse(
            UUID id,
            UUID doLineId,
            UUID productId,
            String sku,
            String productName,
            BigDecimal returnedQty,
            BigDecimal unitCost) {
    }

    public record SalesReturnResponse(
            UUID id,
            String returnNo,
            UUID doId,
            String doNo,
            UUID customerId,
            String customerName,
            UUID warehouseId,
            String warehouseCode,
            LocalDate returnDate,
            String reason,
            String status,
            UUID approvedBy,
            Instant approvedAt,
            long version,
            List<ReturnLineResponse> lines) {
    }
}
