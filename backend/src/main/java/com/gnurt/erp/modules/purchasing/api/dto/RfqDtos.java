package com.gnurt.erp.modules.purchasing.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * RFQ & supplier bid comparison payloads (issue #102). Field names match
 * frontend/src/api/phase7OpsApi.ts.
 */
public final class RfqDtos {

    private RfqDtos() {
    }

    public record RfqLineRequest(
            @NotNull(message = "Product is required") UUID productId,
            @NotNull(message = "Quantity is required")
            @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero") BigDecimal qty,
            @Size(max = 32) String uomCode,
            @Size(max = 255) String notes) {
    }

    public record CreateRfqRequest(
            UUID prId,
            @NotBlank(message = "Title is required") @Size(max = 200) String title,
            @NotNull(message = "Deadline date is required") LocalDate deadlineDate,
            @Size(max = 255) String notes,
            List<@Valid RfqLineRequest> lines) {
    }

    public record RfqBidLineRequest(
            @NotNull(message = "RFQ line is required") UUID rfqLineId,
            @NotNull(message = "Unit price is required")
            @DecimalMin(value = "0", message = "Unit price must be >= 0") BigDecimal unitPrice,
            @DecimalMin(value = "0", message = "Tax rate must be >= 0") BigDecimal taxRate) {
    }

    public record SubmitRfqBidRequest(
            @NotNull(message = "Supplier is required") UUID supplierId,
            @Size(max = 8) String currency,
            @Min(value = 0, message = "Lead time must be >= 0") int leadTimeDays,
            @Size(max = 128) String paymentTerms,
            @Size(max = 255) String notes,
            @NotEmpty(message = "At least one bid line is required")
            List<@Valid RfqBidLineRequest> lines) {
    }

    public record AwardRfqRequest(
            @NotNull(message = "Bid is required") UUID bidId,
            @NotNull(message = "Warehouse is required") UUID warehouseId) {
    }

    public record AwardRfqResponse(
            UUID rfqId,
            String rfqNo,
            UUID bidId,
            UUID poId,
            String poNo,
            String status) {
    }

    public record RfqLineDto(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            BigDecimal qty,
            String uomCode,
            String notes) {
    }

    public record RfqBidLineDto(
            UUID id,
            UUID rfqLineId,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            BigDecimal lineTotal,
            Boolean isLowestPrice) {
    }

    public record RfqBidDto(
            UUID id,
            UUID rfqId,
            UUID supplierId,
            String supplierCode,
            String supplierName,
            String currency,
            int leadTimeDays,
            String paymentTerms,
            String status,
            BigDecimal totalAmount,
            BigDecimal score,
            String notes,
            Boolean isShortestLeadTime,
            Boolean isLowestTotal,
            List<RfqBidLineDto> lines) {
    }

    public record RfqDto(
            UUID id,
            String rfqNo,
            UUID prId,
            String prNo,
            String title,
            LocalDate deadlineDate,
            String status,
            UUID awardedBidId,
            UUID awardedPoId,
            String awardedPoNo,
            String notes,
            Integer bidCount,
            Integer lineCount,
            long version,
            List<RfqLineDto> lines,
            List<RfqBidDto> bids) {
    }

    public record RfqComparisonLineCellDto(
            UUID rfqLineId,
            UUID bidId,
            UUID supplierId,
            BigDecimal unitPrice,
            BigDecimal taxRate,
            BigDecimal lineTotal,
            Boolean isLowestUnitPrice) {
    }

    public record RfqComparisonLineRowDto(
            UUID rfqLineId,
            UUID productId,
            String sku,
            String productName,
            BigDecimal qty,
            String uomCode,
            BigDecimal lowestUnitPrice,
            List<RfqComparisonLineCellDto> cells) {
    }

    public record RfqComparisonDto(
            UUID rfqId,
            String rfqNo,
            String title,
            String status,
            LocalDate deadlineDate,
            String prNo,
            UUID awardedBidId,
            String awardedPoNo,
            UUID lowestBidId,
            UUID shortestLeadTimeBidId,
            UUID recommendedBidId,
            List<RfqBidDto> bids,
            List<RfqComparisonLineRowDto> lines) {
    }
}
