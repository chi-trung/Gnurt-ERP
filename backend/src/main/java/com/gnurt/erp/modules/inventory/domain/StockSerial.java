package com.gnurt.erp.modules.inventory.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Unique serial number tracked from goods receipt to customer delivery (V21, issue #105).
 * State machine: IN_STOCK -> RESERVED -> DELIVERED -> RETURNED (or DEFECTIVE).
 */
@Entity
@Table(name = "stock_serials")
public class StockSerial extends AuditableEntity {

    @Column(name = "serial_no", nullable = false, unique = true, length = 128)
    private String serialNo;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "status", nullable = false, length = 16)
    private String status = "IN_STOCK";

    @Column(name = "grn_id")
    private UUID grnId;

    @Column(name = "supplier_id")
    private UUID supplierId;

    @Column(name = "do_id")
    private UUID doId;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "received_date")
    private LocalDate receivedDate;

    @Column(name = "delivered_date")
    private LocalDate deliveredDate;

    @Column(name = "warranty_end_date")
    private LocalDate warrantyEndDate;

    @Column(name = "notes")
    private String notes;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected StockSerial() {
        // JPA
    }

    public StockSerial(String serialNo, UUID productId, UUID warehouseId, UUID grnId, UUID supplierId,
                       LocalDate receivedDate, String notes) {
        this.serialNo = serialNo;
        this.productId = productId;
        this.warehouseId = warehouseId;
        this.grnId = grnId;
        this.supplierId = supplierId;
        this.receivedDate = receivedDate;
        this.notes = notes;
        this.status = "IN_STOCK";
    }

    public String getSerialNo() {
        return serialNo;
    }

    public UUID getProductId() {
        return productId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public String getStatus() {
        return status;
    }

    public UUID getGrnId() {
        return grnId;
    }

    public UUID getSupplierId() {
        return supplierId;
    }

    public UUID getDoId() {
        return doId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public LocalDate getReceivedDate() {
        return receivedDate;
    }

    public LocalDate getDeliveredDate() {
        return deliveredDate;
    }

    public LocalDate getWarrantyEndDate() {
        return warrantyEndDate;
    }

    public String getNotes() {
        return notes;
    }

    public long getVersion() {
        return version;
    }

    /** Marks the serial as delivered to a customer and stamps the warranty end date. */
    public void dispatch(UUID doId, UUID customerId, LocalDate deliveredDate, int warrantyMonths) {
        if (!"IN_STOCK".equals(status) && !"RESERVED".equals(status)) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Serial " + serialNo + " cannot be dispatched from status " + status);
        }
        this.status = "DELIVERED";
        this.doId = doId;
        this.customerId = customerId;
        this.deliveredDate = deliveredDate;
        this.warrantyEndDate = deliveredDate.plusMonths(Math.max(warrantyMonths, 0));
    }

    public void updateStatus(String newStatus) {
        this.status = newStatus;
    }
}
