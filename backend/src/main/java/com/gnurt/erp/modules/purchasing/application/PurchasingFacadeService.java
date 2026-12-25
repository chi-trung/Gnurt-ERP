package com.gnurt.erp.modules.purchasing.application;

import com.gnurt.erp.modules.purchasing.api.PurchasingFacade;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.RequisitionLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.RequisitionResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.SaveRequisitionRequest;
import com.gnurt.erp.modules.purchasing.domain.SupplierBill;
import com.gnurt.erp.modules.purchasing.infrastructure.SupplierBillRepository;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class PurchasingFacadeService implements PurchasingFacade {

    private final SupplierBillRepository billRepository;
    private final PurchaseRequisitionService requisitionService;
    private final JdbcTemplate jdbcTemplate;

    public PurchasingFacadeService(SupplierBillRepository billRepository,
                                   PurchaseRequisitionService requisitionService,
                                   JdbcTemplate jdbcTemplate) {
        this.billRepository = billRepository;
        this.requisitionService = requisitionService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional(readOnly = true)
    public List<IncomingPoQty> findIncomingPurchaseOrderQty() {
        return jdbcTemplate.query("""
                select o.warehouse_id, l.product_id,
                       sum(l.ordered_qty - l.received_qty) as remaining
                from purchase_order_lines l
                join purchase_orders o on o.id = l.po_id
                where o.status in ('APPROVED', 'PARTIALLY_RECEIVED')
                  and (l.ordered_qty - l.received_qty) > 0
                group by o.warehouse_id, l.product_id
                """, (rs, rowNum) -> new IncomingPoQty(
                rs.getObject("warehouse_id", UUID.class),
                rs.getObject("product_id", UUID.class),
                rs.getBigDecimal("remaining")), new Object[0]);
    }

    @Override
    @Transactional
    public RequisitionDraft createDraftRequisition(RequisitionDraftCommand command) {
        List<RequisitionLineRequest> lines = new ArrayList<>();
        for (RequisitionDraftLine line : command.lines()) {
            lines.add(new RequisitionLineRequest(line.productId(), line.qty(), line.estimatedPrice(), null));
        }
        RequisitionResponse pr = requisitionService.create(new SaveRequisitionRequest(
                command.branchId(), LocalDate.now(), command.neededDate(), command.notes(), lines),
                null, command.branchId());
        return new RequisitionDraft(pr.id(), pr.prNo());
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
