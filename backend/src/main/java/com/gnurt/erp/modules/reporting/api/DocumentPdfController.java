package com.gnurt.erp.modules.reporting.api;

import com.gnurt.erp.modules.reporting.application.DocumentPdfService;
import com.gnurt.erp.modules.reporting.application.DocumentPdfService.RenderedPdf;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Streams print-ready PDFs for the five printable documents (issue #30,
 * docs/04-api-conventions.md §3 GET .../{id}/pdf).
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Reporting - Document PDFs")
public class DocumentPdfController {

    private final DocumentPdfService pdfService;

    public DocumentPdfController(DocumentPdfService pdfService) {
        this.pdfService = pdfService;
    }

    @GetMapping("/purchasing/orders/{id}/pdf")
    @PreAuthorize("hasAuthority('purchasing:po:read')")
    @Operation(summary = "Download a purchase order as a print-ready PDF")
    public ResponseEntity<byte[]> purchaseOrderPdf(@PathVariable UUID id) {
        return pdfResponse(pdfService.purchaseOrder(id));
    }

    @GetMapping("/inventory/grns/{id}/pdf")
    @PreAuthorize("hasAuthority('inventory:grn:write')")
    @Operation(summary = "Download a goods receipt note as a print-ready PDF")
    public ResponseEntity<byte[]> goodsReceiptPdf(@PathVariable UUID id) {
        return pdfResponse(pdfService.goodsReceiptNote(id));
    }

    @GetMapping("/inventory/dos/{id}/pdf")
    @PreAuthorize("hasAuthority('inventory:do:write')")
    @Operation(summary = "Download a delivery order as a print-ready PDF")
    public ResponseEntity<byte[]> deliveryOrderPdf(@PathVariable UUID id) {
        return pdfResponse(pdfService.deliveryOrder(id));
    }

    @GetMapping("/sales/orders/{id}/pdf")
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Download a sales order as a print-ready PDF")
    public ResponseEntity<byte[]> salesOrderPdf(@PathVariable UUID id) {
        return pdfResponse(pdfService.salesOrder(id));
    }

    @GetMapping("/sales/invoices/{id}/pdf")
    @PreAuthorize("hasAuthority('sales:order:read')")
    @Operation(summary = "Download a sales invoice as a print-ready PDF")
    public ResponseEntity<byte[]> salesInvoicePdf(@PathVariable UUID id) {
        return pdfResponse(pdfService.salesInvoice(id));
    }

    private ResponseEntity<byte[]> pdfResponse(RenderedPdf pdf) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pdf.fileName() + "\"")
                .body(pdf.bytes());
    }
}
