package com.gnurt.erp.modules.reporting.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Read-only print models shared by the PDF document templates (issue #30).
 * Amounts arrive as {@link BigDecimal} in NUMERIC(19,4) precision and are formatted for display
 * only inside {@code PdfHtmlTemplate}.
 */
public final class DocumentPrintModels {

    private DocumentPrintModels() {
    }

    public record CompanyView(String name, String taxCode, String address, String email, String phone,
                              String currency) {
    }

    public record PartnerView(String code, String name, String taxCode, String address, String phone) {
    }

    public record LineView(String code, String description, BigDecimal qty, BigDecimal unitPrice,
                           BigDecimal discountRate, BigDecimal taxRate, BigDecimal lineTotal) {
    }

    /**
     * Everything the print template needs for one business document.
     *
     * @param showPricingColumns true for PO/SO/Invoice (discount + tax columns); false for GRN/DO
     * @param showTotals         true when the document carries subtotal/discount/VAT/total
     */
    public record DocumentView(
            String docType,
            String title,
            String docNo,
            LocalDate docDate,
            String status,
            String partnerLabel,
            PartnerView partner,
            String warehouseName,
            String shippingAddress,
            String notes,
            List<LineView> lines,
            boolean showPricingColumns,
            String unitPriceLabel,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            boolean showTotals,
            CompanyView company) {

        public BigDecimal totalQuantity() {
            return lines.stream()
                    .map(LineView::qty)
                    .filter(java.util.Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal totalLineValue() {
            return lines.stream()
                    .map(LineView::lineTotal)
                    .filter(java.util.Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }
}
