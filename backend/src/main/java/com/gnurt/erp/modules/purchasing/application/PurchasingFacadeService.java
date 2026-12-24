package com.gnurt.erp.modules.purchasing.application;

import com.gnurt.erp.modules.purchasing.api.PurchasingFacade;
import com.gnurt.erp.modules.purchasing.domain.SupplierBill;
import com.gnurt.erp.modules.purchasing.infrastructure.SupplierBillRepository;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class PurchasingFacadeService implements PurchasingFacade {

    private final SupplierBillRepository billRepository;

    public PurchasingFacadeService(SupplierBillRepository billRepository) {
        this.billRepository = billRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public BillState findBill(UUID billId) {
        SupplierBill bill = billRepository.findById(billId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Supplier bill not found: " + billId));
        return new BillState(bill.getId(), bill.getBillNo(), bill.getSupplierId(),
                bill.getTotalAmount(), bill.getPaidAmount(), bill.getStatus().name());
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<OpenPayable> findOpenPayables() {
        return billRepository.findOpenBills().stream()
                .filter(bill -> bill.getTotalAmount().subtract(bill.getPaidAmount()).signum() > 0)
                .map(bill -> new OpenPayable(bill.getId(), bill.getSupplierId(),
                        bill.getDueDate(), bill.getTotalAmount().subtract(bill.getPaidAmount())))
                .toList();
    }

    @Override
    @Transactional
    public void applyBillPayment(UUID billId, BigDecimal amount) {
        SupplierBill bill = billRepository.findById(billId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Supplier bill not found: " + billId));
        bill.applyPayment(amount);
        billRepository.saveAndFlush(bill);
    }
}
