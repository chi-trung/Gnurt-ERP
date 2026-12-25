package com.gnurt.erp.modules.reporting.infrastructure;

import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;

/**
 * Renders an XHTML string to PDF bytes with OpenHTMLtoPDF (issue #30).
 *
 * <p>A Unicode TrueType font is registered when one is found on the host so Vietnamese
 * diacritics render correctly; otherwise PDFBox's built-in Helvetica is used.</p>
 */
@Component
public class PdfRenderer {

    private static final Logger log = LoggerFactory.getLogger(PdfRenderer.class);
    private static final String FONT_FAMILY = "DocumentSans";
    private static final List<String> UNICODE_FONT_CANDIDATES = List.of(
            "C:/Windows/Fonts/arial.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
            "/usr/share/fonts/dejavu/DejaVuSans.ttf",
            "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
            "/Library/Fonts/Arial.ttf",
            "/System/Library/Fonts/Supplemental/Arial.ttf");

    private volatile File unicodeFont;

    public byte[] render(String xhtml) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withHtmlContent(xhtml, null);
            File font = resolveUnicodeFont();
            if (font != null) {
                builder.useFont(font, FONT_FAMILY);
            }
            builder.toStream(out);
            builder.run();
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("PDF rendering failed", ex);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Failed to render the PDF document");
        }
    }

    private File resolveUnicodeFont() {
        File cached = unicodeFont;
        if (cached != null) {
            return cached;
        }
        for (String candidate : UNICODE_FONT_CANDIDATES) {
            File file = new File(candidate);
            if (file.isFile() && file.canRead()) {
                unicodeFont = file;
                return file;
            }
        }
        return null;
    }
}
