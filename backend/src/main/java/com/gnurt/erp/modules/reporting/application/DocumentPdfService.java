package com.gnurt.erp.modules.reporting.application;

import com.gnurt.erp.modules.reporting.application.DocumentPrintModels.DocumentView;
import com.gnurt.erp.modules.reporting.infrastructure.DocumentPrintQueryRepository;
import com.gnurt.erp.modules.reporting.infrastructure.PdfHtmlTemplate;
import com.gnurt.erp.modules.reporting.infrastructure.PdfRenderer;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Generates print-ready PDFs for PO, GRN, SO, DO and Sales Invoice (issue #30).
 * All documents are read through the reporting module's read-only query repository.
 */
@Service
public class DocumentPdfService {

    private final DocumentPrintQueryRepository queryRepository;
    private final PdfRenderer pdfRenderer;

    public DocumentPdfService(DocumentPrintQueryRepository queryRepository, PdfRenderer pdfRenderer) {
        this.queryRepository = queryRepository;
        this.pdfRenderer = pdfRenderer;
    }

    @Transactional(readOnly = true)
    public RenderedPdf purchaseOrder(UUID id) {
        return render(queryRepository.findPurchaseOrder(id).orElseThrow(
                () -> notFound("Purchase order", id)));
    }

    @Transactional(readOnly = true)
    public RenderedPdf goodsReceiptNote(UUID id) {
        return render(queryRepository.findGoodsReceiptNote(id).orElseThrow(
                () -> notFound("Goods receipt note", id)));
    }

    @Transactional(readOnly = true)
    public RenderedPdf deliveryOrder(UUID id) {
        return render(queryRepository.findDeliveryOrder(id).orElseThrow(
                () -> notFound("Delivery order", id)));
    }

    @Transactional(readOnly = true)
    public RenderedPdf salesOrder(UUID id) {
        return render(queryRepository.findSalesOrder(id).orElseThrow(
                () -> notFound("Sales order", id)));
    }

    @Transactional(readOnly = true)
    public RenderedPdf salesInvoice(UUID id) {
        return render(queryRepository.findSalesInvoice(id).orElseThrow(
                () -> notFound("Sales invoice", id)));
    }

    private RenderedPdf render(DocumentView document) {
        byte[] bytes = pdfRenderer.render(PdfHtmlTemplate.render(document));
        return new RenderedPdf(bytes, document.docNo() + ".pdf");
    }

    private AppException notFound(String label, UUID id) {
        return new AppException(ErrorCode.RESOURCE_NOT_FOUND, label + " " + id + " was not found");
    }

    public record RenderedPdf(byte[] bytes, String fileName) {
    }
}
