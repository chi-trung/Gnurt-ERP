package com.gnurt.erp.modules.reporting.infrastructure;

import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.CompanyView;
import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.DocumentView;
import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.LineView;
import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.PartnerView;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Renders a {@link DocumentView} into well-formed XHTML 1.0 + CSS 2.1 consumed by
 * OpenHTMLtoPDF (issue #30). Every interpolated value is HTML-escaped.
 */
public final class PdfHtmlTemplate {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final String CSS = """
            @page {
              size: A4;
              margin: 14mm 12mm 16mm 12mm;
              @bottom-right {
                content: "Page " counter(page) " of " counter(pages);
                font-family: "DocumentSans", Helvetica, sans-serif;
                font-size: 8pt;
                color: #555;
              }
              @bottom-left {
                content: "%s";
                font-family: "DocumentSans", Helvetica, sans-serif;
                font-size: 8pt;
                color: #555;
              }
            }
            body { font-family: "DocumentSans", Helvetica, sans-serif; font-size: 9.5pt; color: #111; }
            .header-table { width: 100%%; border-collapse: collapse; margin-bottom: 10px; }
            .company-name { font-size: 14pt; font-weight: bold; }
            .muted { color: #555; font-size: 8.5pt; }
            .doc-title { text-align: right; font-size: 15pt; font-weight: bold; letter-spacing: 1px; }
            .doc-meta { text-align: right; font-size: 9pt; }
            .status { display: inline-block; border: 0.6pt solid #333; padding: 1px 6px; font-size: 8pt; }
            .info-table { width: 100%%; border-collapse: collapse; margin: 8px 0 12px 0; }
            .info-table td { vertical-align: top; padding: 2px 4px; font-size: 9pt; }
            .info-label { color: #555; width: 90px; }
            table.lines { width: 100%%; border-collapse: collapse; table-layout: fixed; }
            table.lines th {
              background-color: #f0f0f0; border-top: 1pt solid #333; border-bottom: 0.8pt solid #333;
              padding: 4px 5px; font-size: 8.5pt; text-align: left;
            }
            table.lines td { border-bottom: 0.4pt solid #ccc; padding: 4px 5px; font-size: 9pt; }
            table.lines tr { page-break-inside: avoid; }
            .num { text-align: right; font-variant-numeric: tabular-nums; }
            .idx { width: 26px; text-align: center; }
            .totals { width: 100%%; margin-top: 10px; border-collapse: collapse; }
            .totals td { padding: 2px 4px; font-size: 9.5pt; }
            .totals .label { text-align: right; color: #333; }
            .totals .value { text-align: right; width: 130px; font-variant-numeric: tabular-nums; }
            .grand td { font-weight: bold; font-size: 11pt; border-top: 1pt solid #333; padding-top: 4px; }
            .notes { margin-top: 12px; font-size: 9pt; }
            .signatures { width: 100%%; margin-top: 34px; border-collapse: collapse; page-break-inside: avoid; }
            .signatures td { width: 25%%; text-align: center; font-size: 8.5pt; padding-top: 4px; }
            .sig-line { height: 48px; }
            .sig-role { font-weight: bold; }
            """;

    private PdfHtmlTemplate() {
    }

    public static String render(DocumentView doc) {
        StringBuilder html = new StringBuilder(4096);
        html.append("<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.0 Strict//EN\" ")
                .append("\"http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd\">")
                .append("<html xmlns=\"http://www.w3.org/1999/xhtml\"><head>")
                .append("<meta http-equiv=\"Content-Type\" content=\"text/html; charset=UTF-8\" />")
                .append("<title>").append(escape(doc.docNo())).append("</title>")
                .append("<style type=\"text/css\">")
                .append(CSS.formatted(escape(doc.docType().replace('_', ' '))))
                .append("</style></head><body>");

        appendCompanyHeader(html, doc);
        appendPartnerBlock(html, doc);
        appendLinesTable(html, doc);
        if (doc.showTotals()) {
            appendTotals(html, doc);
        } else {
            appendQuantityTotals(html, doc);
        }
        appendNotes(html, doc);
        appendSignatures(html, doc);

        html.append("</body></html>");
        return html.toString();
    }

    private static void appendCompanyHeader(StringBuilder html, DocumentView doc) {
        CompanyView company = doc.company();
        html.append("<table class=\"header-table\"><tr><td>")
                .append("<div class=\"company-name\">").append(escape(company.name())).append("</div>");
        appendIfPresent(html, "Tax code: ", company.taxCode(), "muted");
        appendIfPresent(html, "", company.address(), "muted");
        String contact = joinNonBlank(company.phone(), company.email());
        if (!contact.isBlank()) {
            html.append("<div class=\"muted\">").append(escape(contact)).append("</div>");
        }
        html.append("</td><td>")
                .append("<div class=\"doc-title\">").append(escape(doc.title())).append("</div>")
                .append("<div class=\"doc-meta\"><b>").append(escape(doc.docNo())).append("</b></div>")
                .append("<div class=\"doc-meta\">Date: ").append(formatDate(doc.docDate())).append("</div>")
                .append("<div class=\"doc-meta\"><span class=\"status\">")
                .append(escape(doc.status())).append("</span></div>")
                .append("</td></tr></table>");
    }

    private static void appendPartnerBlock(StringBuilder html, DocumentView doc) {
        PartnerView partner = doc.partner();
        html.append("<table class=\"info-table\"><tr><td style=\"width:55%\">")
                .append("<table class=\"info-table\">");
        infoRow(html, doc.partnerLabel() + ":", partner.name());
        infoRow(html, "Code:", partner.code());
        infoRow(html, "Tax code:", partner.taxCode());
        infoRow(html, "Address:", partner.address());
        infoRow(html, "Phone:", partner.phone());
        html.append("</table></td><td style=\"width:45%\"><table class=\"info-table\">");
        infoRow(html, "Warehouse:", doc.warehouseName());
        infoRow(html, "Ship to:", doc.shippingAddress());
        infoRow(html, "Document no.:", doc.docNo());
        infoRow(html, "Currency:", doc.company().currency());
        html.append("</table></td></tr></table>");
    }

    private static void appendLinesTable(StringBuilder html, DocumentView doc) {
        html.append("<table class=\"lines\"><thead><tr>")
                .append("<th class=\"idx\">#</th>");
        if (doc.showPricingColumns()) {
            html.append("<th style=\"width:85px\">SKU</th>")
                    .append("<th>Description</th>")
                    .append("<th class=\"num\" style=\"width:70px\">Qty</th>")
                    .append("<th class=\"num\" style=\"width:85px\">").append(escape(doc.unitPriceLabel())).append("</th>")
                    .append("<th class=\"num\" style=\"width:50px\">Disc %</th>")
                    .append("<th class=\"num\" style=\"width:50px\">Tax %</th>")
                    .append("<th class=\"num\" style=\"width:95px\">Line total</th>");
        } else {
            html.append("<th style=\"width:100px\">SKU</th>")
                    .append("<th>Description</th>")
                    .append("<th class=\"num\" style=\"width:75px\">Qty</th>")
                    .append("<th class=\"num\" style=\"width:95px\">").append(escape(doc.unitPriceLabel())).append("</th>")
                    .append("<th class=\"num\" style=\"width:105px\">Line total</th>");
        }
        html.append("</tr></thead><tbody>");

        int index = 1;
        for (LineView line : doc.lines()) {
            html.append("<tr><td class=\"idx\">").append(index++).append("</td>")
                    .append("<td>").append(escape(nullToDash(line.code()))).append("</td>")
                    .append("<td>").append(escape(nullToDash(line.description()))).append("</td>")
                    .append("<td class=\"num\">").append(formatQty(line.qty())).append("</td>")
                    .append("<td class=\"num\">").append(formatMoney(line.unitPrice())).append("</td>");
            if (doc.showPricingColumns()) {
                html.append("<td class=\"num\">").append(formatPercent(line.discountRate())).append("</td>")
                        .append("<td class=\"num\">").append(formatPercent(line.taxRate())).append("</td>");
            }
            html.append("<td class=\"num\">").append(formatMoney(line.lineTotal())).append("</td></tr>");
        }
        html.append("</tbody></table>");
    }

    private static void appendTotals(StringBuilder html, DocumentView doc) {
        html.append("<table class=\"totals\">");
        totalRow(html, "Subtotal", formatMoney(doc.subtotal()), false);
        totalRow(html, "Discount", formatMoney(doc.discountAmount()), false);
        totalRow(html, "VAT", formatMoney(doc.taxAmount()), false);
        totalRow(html, "Grand total (" + escape(doc.company().currency()) + ")",
                formatMoney(doc.totalAmount()), true);
        if (doc.paidAmount() != null) {
            totalRow(html, "Paid", formatMoney(doc.paidAmount()), false);
            BigDecimal outstanding = nullToZero(doc.totalAmount()).subtract(nullToZero(doc.paidAmount()));
            totalRow(html, "Outstanding", formatMoney(outstanding), false);
        }
        html.append("</table>");
    }

    private static void appendQuantityTotals(StringBuilder html, DocumentView doc) {
        html.append("<table class=\"totals\">");
        totalRow(html, "Total quantity", formatQty(doc.totalQuantity()), false);
        totalRow(html, "Total value (" + escape(doc.company().currency()) + ")",
                formatMoney(doc.totalLineValue()), true);
        html.append("</table>");
    }

    private static void appendNotes(StringBuilder html, DocumentView doc) {
        if (doc.notes() != null && !doc.notes().isBlank()) {
            html.append("<div class=\"notes\"><b>Notes:</b> ")
                    .append(escape(doc.notes())).append("</div>");
        }
    }

    private static void appendSignatures(StringBuilder html, DocumentView doc) {
        boolean salesSide = doc.docType().equals("SALES_ORDER") || doc.docType().equals("SALES_INVOICE");
        html.append("<table class=\"signatures\"><tr>")
                .append("<td><div class=\"sig-role\">Prepared by</div><div class=\"sig-line\"></div>")
                .append("<div class=\"muted\">Signature &amp; full name</div></td>")
                .append("<td><div class=\"sig-role\">Approved by</div><div class=\"sig-line\"></div>")
                .append("<div class=\"muted\">Signature &amp; full name</div></td>");
        if (salesSide) {
            html.append("<td><div class=\"sig-role\">Delivered by</div><div class=\"sig-line\"></div>")
                    .append("<div class=\"muted\">Signature &amp; full name</div></td>")
                    .append("<td><div class=\"sig-role\">Customer</div><div class=\"sig-line\"></div>")
                    .append("<div class=\"muted\">Signature &amp; full name</div></td>");
        } else {
            html.append("<td><div class=\"sig-role\">Received by</div><div class=\"sig-line\"></div>")
                    .append("<div class=\"muted\">Signature &amp; full name</div></td>")
                    .append("<td><div class=\"sig-role\">Supplier</div><div class=\"sig-line\"></div>")
                    .append("<div class=\"muted\">Signature &amp; full name</div></td>");
        }
        html.append("</tr></table>");
    }

    // ---------------------------------------------------------------- helpers

    private static void infoRow(StringBuilder html, String label, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        html.append("<tr><td class=\"info-label\">").append(escape(label)).append("</td><td>")
                .append(escape(value)).append("</td></tr>");
    }

    private static void appendIfPresent(StringBuilder html, String prefix, String value, String cssClass) {
        if (value == null || value.isBlank()) {
            return;
        }
        html.append("<div class=\"").append(cssClass).append("\">").append(escape(prefix + value)).append("</div>");
    }

    private static void totalRow(StringBuilder html, String label, String value, boolean grand) {
        html.append(grand ? "<tr class=\"grand\">" : "<tr>")
                .append("<td class=\"label\">").append(escape(label)).append("</td>")
                .append("<td class=\"value\">").append(escape(value)).append("</td></tr>");
    }

    private static String joinNonBlank(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part != null && !part.isBlank()) {
                if (!sb.isEmpty()) {
                    sb.append(" | ");
                }
                sb.append(part);
            }
        }
        return sb.toString();
    }

    private static String formatMoney(BigDecimal value) {
        if (value == null) {
            return "0.00";
        }
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value.setScale(2, RoundingMode.HALF_UP));
    }

    private static String formatQty(BigDecimal value) {
        if (value == null) {
            return "0";
        }
        DecimalFormat format = new DecimalFormat("#,##0.####", DecimalFormatSymbols.getInstance(Locale.US));
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value);
    }

    private static String formatPercent(BigDecimal value) {
        if (value == null) {
            return "0%";
        }
        DecimalFormat format = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US));
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value) + "%";
    }

    private static String formatDate(LocalDate value) {
        return value == null ? "-" : DATE_FORMAT.format(value);
    }

    private static String nullToDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
