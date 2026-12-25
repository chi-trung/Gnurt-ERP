package com.gnurt.erp.modules.purchasing.application;

import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.ThreeWayMatchLineResponse;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.ThreeWayMatchResponse;
import com.gnurt.erp.modules.purchasing.domain.PurchaseOrder;
import com.gnurt.erp.modules.purchasing.domain.PurchaseOrderLine;
import com.gnurt.erp.modules.purchasing.domain.SupplierBill;
import com.gnurt.erp.modules.purchasing.domain.SupplierBillLine;
import com.gnurt.erp.modules.purchasing.infrastructure.PurchaseOrderRepository;
import com.gnurt.erp.modules.purchasing.infrastructure.SupplierBillRepository;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 3-Way Matching Engine (issue #101, docs/design/issue-101-three-way-matching.md):
 * validates a supplier bill against the purchase order price and the confirmed GRN quantities
 * (minus quantities already billed on other bills).
 */
@Service
public class ThreeWayMatchService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final SupplierBillRepository billRepository;
    private final PurchaseOrderRepository orderRepository;
    private final MasterDataFacade masterDataFacade;
    private final JdbcTemplate jdbcTemplate;

    public ThreeWayMatchService(SupplierBillRepository billRepository,
                                PurchaseOrderRepository orderRepository,
                                MasterDataFacade masterDataFacade,
                                JdbcTemplate jdbcTemplate) {
        this.billRepository = billRepository;
        this.orderRepository = orderRepository;
        this.masterDataFacade = masterDataFacade;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public ThreeWayMatchResponse evaluate(UUID billId) {
        SupplierBill bill = billRepository.findWithLinesById(billId)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Supplier bill not found: " + billId));
        return evaluate(bill);
    }

    @Transactional(readOnly = true)
    public ThreeWayMatchResponse evaluate(SupplierBill bill) {
        BigDecimal tolerance = masterDataFacade.threeWayPriceTolerancePct();
        if (bill.getPoId() == null) {
            return new ThreeWayMatchResponse(bill.getId(), bill.getBillNo(), null, tolerance,
                    "UNMATCHED", List.of());
        }
        PurchaseOrder po = orderRepository.findWithLinesById(bill.getPoId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Purchase order not found: " + bill.getPoId()));

        Map<UUID, BigDecimal> receivedByProduct = quantityByProduct("""
                select l.product_id, coalesce(sum(l.received_qty), 0) as qty
                from goods_receipt_note_lines l
                join goods_receipt_notes g on g.id = l.grn_id
                where g.po_id = ? and g.status = 'CONFIRMED'
                group by l.product_id
                """, po.getId());
        Map<UUID, BigDecimal> billedByProduct = quantityByProduct("""
                select l.product_id, coalesce(sum(l.qty), 0) as qty
                from supplier_bill_lines l
                join supplier_bills b on b.id = l.bill_id
                where b.po_id = ? and b.status <> 'CANCELLED' and b.id <> ?
                group by l.product_id
                """, po.getId(), bill.getId());

        Map<UUID, PurchaseOrderLine> poLines = new HashMap<>();
        for (PurchaseOrderLine line : po.getLines()) {
            poLines.put(line.getProductId(), line);
        }
        List<UUID> productIds = new ArrayList<>();
        for (SupplierBillLine line : bill.getLines()) {
            if (line.getProductId() != null) {
                productIds.add(line.getProductId());
            }
        }
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);

        List<ThreeWayMatchLineResponse> lines = new ArrayList<>();
        boolean anyQty = false;
        boolean anyPrice = false;
        int lineNo = 1;
        for (SupplierBillLine line : bill.getLines()) {
            UUID productId = line.getProductId();
            PurchaseOrderLine poLine = productId == null ? null : poLines.get(productId);
            BigDecimal poQty = poLine == null ? zero() : poLine.getOrderedQty();
            BigDecimal poUnitPrice = poLine == null ? zero() : poLine.getUnitPrice();
            BigDecimal grnReceived = productId == null ? zero()
                    : receivedByProduct.getOrDefault(productId, zero());
            BigDecimal previouslyBilled = productId == null ? zero()
                    : billedByProduct.getOrDefault(productId, zero());
            BigDecimal billQty = line.getQty();
            BigDecimal billUnitPrice = line.getUnitPrice();

            BigDecimal billableQty = grnReceived.subtract(previouslyBilled);
            BigDecimal qtyVariance = billQty.subtract(billableQty).setScale(4, RoundingMode.HALF_UP);
            BigDecimal priceVariancePct = priceVariancePct(billUnitPrice, poUnitPrice);

            boolean qtyBad = productId != null && poLine != null && qtyVariance.signum() > 0;
            boolean priceBad = productId != null && poLine != null
                    && priceVariancePct.compareTo(tolerance) > 0;
            String lineStatus;
            if (qtyBad && priceBad) {
                lineStatus = "BOTH_VARIANCE";
            } else if (qtyBad) {
                lineStatus = "QTY_VARIANCE";
            } else if (priceBad) {
                lineStatus = "PRICE_VARIANCE";
            } else {
                lineStatus = "MATCHED";
            }
            anyQty |= qtyBad;
            anyPrice |= priceBad;

            ProductInfo product = productId == null ? null : products.get(productId);
            lines.add(new ThreeWayMatchLineResponse(
                    lineNo++,
                    productId,
                    product != null ? product.sku() : null,
                    product != null ? product.name() : line.getDescription(),
                    poQty.setScale(4, RoundingMode.HALF_UP),
                    poUnitPrice.setScale(4, RoundingMode.HALF_UP),
                    grnReceived.setScale(4, RoundingMode.HALF_UP),
                    previouslyBilled.setScale(4, RoundingMode.HALF_UP),
                    billQty.setScale(4, RoundingMode.HALF_UP),
                    billUnitPrice.setScale(4, RoundingMode.HALF_UP),
                    qtyVariance,
                    priceVariancePct,
                    lineStatus));
        }

        String overallStatus = anyQty && anyPrice ? "BOTH_VARIANCE"
                : anyQty ? "QTY_VARIANCE"
                : anyPrice ? "PRICE_VARIANCE"
                : "MATCHED";
        return new ThreeWayMatchResponse(bill.getId(), bill.getBillNo(), po.getPoNo(),
                tolerance, overallStatus, lines);
    }

    private BigDecimal priceVariancePct(BigDecimal billUnitPrice, BigDecimal poUnitPrice) {
        if (poUnitPrice == null || poUnitPrice.signum() == 0) {
            return zero();
        }
        BigDecimal diff = billUnitPrice.subtract(poUnitPrice).abs();
        return diff.multiply(HUNDRED).divide(poUnitPrice, 4, RoundingMode.HALF_UP);
    }

    private Map<UUID, BigDecimal> quantityByProduct(String sql, Object... args) {
        Map<UUID, BigDecimal> result = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            UUID productId = rs.getObject("product_id", UUID.class);
            BigDecimal qty = rs.getBigDecimal("qty");
            if (productId != null) {
                result.put(productId, qty == null ? zero() : qty.setScale(4, RoundingMode.HALF_UP));
            }
        }, args);
        return result;
    }

    private BigDecimal zero() {
        return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }
}
