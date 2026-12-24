package com.gnurt.erp.modules.sales.application;

import com.gnurt.erp.modules.sales.api.SalesFacade;
import com.gnurt.erp.modules.sales.domain.SalesInvoice;
import com.gnurt.erp.modules.sales.infrastructure.SalesInvoiceRepository;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class SalesFacadeService implements SalesFacade {

    private final SalesInvoiceRepository invoiceRepository;

    public SalesFacadeService(SalesInvoiceRepository invoiceRepository) {
        this.invoiceRepository = invoiceRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public InvoiceState findInvoice(UUID invoiceId) {
        SalesInvoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Sales invoice not found: " + invoiceId));
        return new InvoiceState(invoice.getId(), invoice.getInvoiceNo(), invoice.getCustomerId(),
                invoice.getTotalAmount(), invoice.getPaidAmount(), invoice.getStatus().name());
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<OpenReceivable> findOpenReceivables() {
        return invoiceRepository.findOpenInvoices().stream()
                .filter(invoice -> invoice.getTotalAmount().subtract(invoice.getPaidAmount()).signum() > 0)
                .map(invoice -> new OpenReceivable(invoice.getId(), invoice.getCustomerId(),
                        invoice.getDueDate(), invoice.getTotalAmount().subtract(invoice.getPaidAmount())))
                .toList();
    }

    @Override
    @Transactional
    public void applyInvoicePayment(UUID invoiceId, BigDecimal amount) {
        SalesInvoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Sales invoice not found: " + invoiceId));
        invoice.applyPayment(amount);
        invoiceRepository.saveAndFlush(invoice);
    }
}
