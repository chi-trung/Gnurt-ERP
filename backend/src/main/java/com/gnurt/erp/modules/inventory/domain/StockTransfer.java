package com.gnurt.erp.modules.inventory.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Inter-warehouse stock transfer (docs/02-business-flows.md §1.3, issue #24).
 * {@code DRAFT → COMPLETED | CANCELLED}.
 */
@Entity
@Table(name = "stock_transfers")
public class StockTransfer extends AuditableEntity {

    @Column(name = "transfer_no", nullable = false, unique = true, length = 64)
    private String transferNo;

    @Column(name = "from_warehouse_id", nullable = false)
    private UUID fromWarehouseId;

    @Column(name = "to_warehouse_id", nullable = false)
    private UUID toWarehouseId;

    @Column(name = "transfer_date", nullable = false)
    private LocalDate transferDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TransferStatus status = TransferStatus.DRAFT;

    @Column(name = "notes")
    private String notes;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "transfer", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("productId ASC")
    private List<StockTransferLine> lines = new ArrayList<>();

    protected StockTransfer() {
        // JPA
    }

    public StockTransfer(String transferNo, UUID fromWarehouseId, UUID toWarehouseId,
                         LocalDate transferDate, String notes) {
        this.transferNo = transferNo;
        this.fromWarehouseId = fromWarehouseId;
        this.toWarehouseId = toWarehouseId;
        this.transferDate = transferDate;
        this.notes = notes;
        this.status = TransferStatus.DRAFT;
    }

    public String getTransferNo() {
        return transferNo;
    }

    public UUID getFromWarehouseId() {
        return fromWarehouseId;
    }

    public UUID getToWarehouseId() {
        return toWarehouseId;
    }

    public LocalDate getTransferDate() {
        return transferDate;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public long getVersion() {
        return version;
    }

    public List<StockTransferLine> getLines() {
        return lines;
    }

    public void update(UUID fromWarehouseId, UUID toWarehouseId, LocalDate transferDate, String notes) {
        if (fromWarehouseId != null) {
            this.fromWarehouseId = fromWarehouseId;
        }
        if (toWarehouseId != null) {
            this.toWarehouseId = toWarehouseId;
        }
        if (transferDate != null) {
            this.transferDate = transferDate;
        }
        if (notes != null) {
            this.notes = notes;
        }
    }

    public void replaceLines(List<StockTransferLine> newLines) {
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
    }

    public void complete() {
        if (!status.canComplete()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot complete a stock transfer in status " + status);
        }
        this.status = TransferStatus.COMPLETED;
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a stock transfer in status " + status);
        }
        this.status = TransferStatus.CANCELLED;
    }
}
