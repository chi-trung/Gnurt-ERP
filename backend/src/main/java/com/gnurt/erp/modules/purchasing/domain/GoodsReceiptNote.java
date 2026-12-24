package com.gnurt.erp.modules.purchasing.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Goods Receipt Note against an approved Purchase Order
 * (docs/02-business-flows.md §1.1 & §2.3, docs/design/issue-25-grn-supplier-bill-api.md).
 */
@Entity
@Table(name = "goods_receipt_notes")
public class GoodsReceiptNote extends AuditableEntity {

    @Column(name = "grn_no", nullable = false, unique = true, length = 64)
    private String grnNo;

    @Column(name = "po_id", nullable = false)
    private UUID poId;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "receipt_date", nullable = false)
    private LocalDate receiptDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private GrnStatus status = GrnStatus.DRAFT;

    @Column(name = "notes")
    private String notes;

    @Column(name = "confirmed_by")
    private UUID confirmedBy;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "note", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<GoodsReceiptNoteLine> lines = new ArrayList<>();

    protected GoodsReceiptNote() {
        // JPA
    }

    public GoodsReceiptNote(String grnNo, UUID poId, UUID supplierId, UUID warehouseId,
                            LocalDate receiptDate, String notes) {
        this.grnNo = grnNo;
        this.poId = poId;
        this.supplierId = supplierId;
        this.warehouseId = warehouseId;
        this.receiptDate = receiptDate;
        this.notes = notes;
        this.status = GrnStatus.DRAFT;
    }

    public String getGrnNo() {
        return grnNo;
    }

    public UUID getPoId() {
        return poId;
    }

    public UUID getSupplierId() {
        return supplierId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public LocalDate getReceiptDate() {
        return receiptDate;
    }

    public GrnStatus getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public UUID getConfirmedBy() {
        return confirmedBy;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public long getVersion() {
        return version;
    }

    public List<GoodsReceiptNoteLine> getLines() {
        return lines;
    }

    public void update(LocalDate receiptDate, String notes) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Goods receipt note can only be edited in DRAFT (status " + status + ")");
        }
        if (receiptDate != null) {
            this.receiptDate = receiptDate;
        }
        if (notes != null) {
            this.notes = notes;
        }
    }

    public void replaceLines(List<GoodsReceiptNoteLine> newLines) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Goods receipt note can only be edited in DRAFT (status " + status + ")");
        }
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
    }

    public void confirm(UUID actorId) {
        if (!status.canConfirm()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot confirm a goods receipt note in status " + status);
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A goods receipt note needs at least one line");
        }
        this.status = GrnStatus.CONFIRMED;
        this.confirmedBy = actorId;
        this.confirmedAt = Instant.now();
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a goods receipt note in status " + status);
        }
        this.status = GrnStatus.CANCELLED;
    }

    public BigDecimal totalCost() {
        return lines.stream().map(GoodsReceiptNoteLine::totalCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
    }
}
