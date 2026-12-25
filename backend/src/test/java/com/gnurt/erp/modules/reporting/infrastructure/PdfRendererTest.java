package com.gnurt.erp.modules.reporting.infrastructure;

import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.CompanyView;
import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.DocumentView;
import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.LineView;
import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.PartnerView;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PdfRendererTest {

    private final PdfRenderer renderer = new PdfRenderer();

    @Test
    void longDocumentsSpanMultiplePagesAndEscapeUserInput() throws Exception {
        List<LineView> lines = new ArrayList<>();
        for (int i = 1; i <= 80; i++) {
            lines.add(new LineView("SKU-" + i, "Máy tính xách tay Dell Latitude 5440 <line " + i + ">",
                    new BigDecimal("2"), new BigDecimal("150.50"), BigDecimal.ZERO,
                    new BigDecimal("10"), new BigDecimal("331.10")));
        }
        DocumentView document = new DocumentView(
                "PURCHASE_ORDER", "PURCHASE ORDER", "PO-2026-00001", LocalDate.of(2026, 1, 15), "APPROVED",
                "Supplier", new PartnerView("SUP-001", "Công ty TNHH Dell Việt Nam", "0312345678",
                "Quận 7, TP. Hồ Chí Minh", "028 1234 5678"),
                "Kho HCM", null, "Giao hàng <b>trước</b> 17h & gọi trước",
                lines, true, "Unit price",
                new BigDecimal("24080.00"), BigDecimal.ZERO, new BigDecimal("2408.00"),
                new BigDecimal("26488.00"), null, true,
                new CompanyView("Gnurt Distribution Co., Ltd.", "0309876543", "Hà Nội", "ops@gnurt.local",
                        "024 0000 1111", "VND"));

        String xhtml = PdfHtmlTemplate.render(document);
        // user input is escaped, never injected as markup
        assertThat(xhtml).doesNotContain("<b>trước</b>");
        assertThat(xhtml).contains("&lt;b&gt;trước&lt;/b&gt;");

        byte[] pdf = renderer.render(xhtml);
        assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        try (PDDocument loaded = PDDocument.load(pdf)) {
            assertThat(loaded.getNumberOfPages()).isGreaterThan(1);
        }
    }

    @Test
    void grnTemplateRendersQuantityTotalsWithoutPricingColumns() throws Exception {
        DocumentView document = new DocumentView(
                "GOODS_RECEIPT", "GOODS RECEIPT NOTE", "GRN-2026-00007", LocalDate.of(2026, 2, 2), "CONFIRMED",
                "Supplier", new PartnerView("SUP-002", "Dell Technologies Vietnam", null, null, null),
                "Kho HCM", null, "Nhập kho A",
                List.of(new LineView("SKU-1", "Dell Latitude 5440", new BigDecimal("5"),
                        new BigDecimal("100"), null, null, new BigDecimal("500"))),
                false, "Unit cost",
                null, null, null, null, null, false,
                new CompanyView("Gnurt Distribution Co., Ltd.", null, null, null, null, "VND"));

        byte[] pdf = renderer.render(PdfHtmlTemplate.render(document));
        try (PDDocument loaded = PDDocument.load(pdf)) {
            assertThat(loaded.getNumberOfPages()).isEqualTo(1);
        }
    }
}
