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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Request for Quotation (V18__init_rfq.sql, issue #102).
 */
@Entity
@Table(name = "rfqs")
public class Rfq extends AuditableEntity {

    @Column(name = "rfq_no", nullable = false, unique = true, length = 64)
    private String rfqNo;

    @Column(name = "pr_id")
    private UUID prId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "deadline_date", nullable = false)
    private LocalDate deadlineDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private RfqStatus status = RfqStatus.DRAFT;

    @Column(name = "awarded_bid_id")
    private UUID awardedBidId;

    @Column(name = "awarded_po_id")
    private UUID awardedPoId;

    @Column(name = "notes")
    private String notes;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "rfq", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RfqLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "rfq", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RfqBid> bids = new ArrayList<>();

    protected Rfq() {
        // JPA
    }

    public Rfq(String rfqNo, UUID prId, String title, LocalDate deadlineDate, String notes) {
        this.rfqNo = rfqNo;
        this.prId = prId;
        this.title = title;
        this.deadlineDate = deadlineDate;
        this.notes = notes;
        this.status = RfqStatus.DRAFT;
    }

    public String getRfqNo() {
        return rfqNo;
    }

    public UUID getPrId() {
        return prId;
    }

    public String getTitle() {
        return title;
    }

    public LocalDate getDeadlineDate() {
        return deadlineDate;
    }

    public RfqStatus getStatus() {
        return status;
    }

    public UUID getAwardedBidId() {
        return awardedBidId;
    }

    public UUID getAwardedPoId() {
        return awardedPoId;
    }

    public String getNotes() {
        return notes;
    }

    public long getVersion() {
        return version;
    }

    public List<RfqLine> getLines() {
        return lines;
    }

    public List<RfqBid> getBids() {
        return bids;
    }

    public void addLine(RfqLine line) {
        line.attachTo(this);
        lines.add(line);
    }

    /** Adding the first supplier bid automatically opens the RFQ. */
    public void markOpen() {
        if (status == RfqStatus.DRAFT) {
            status = RfqStatus.OPEN;
        }
    }

    public void registerBid(RfqBid bid) {
        bid.attachTo(this);
        bids.add(bid);
        markOpen();
    }

    public void award(UUID bidId, UUID poId) {
        if (status == RfqStatus.AWARDED || status == RfqStatus.CANCELLED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "RFQ cannot be awarded in status " + status);
        }
        if (deadlineDate != null && LocalDate.now().isAfter(deadlineDate)) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "The RFQ deadline has passed and it can no longer be awarded");
        }
        this.awardedBidId = bidId;
        this.awardedPoId = poId;
        this.status = RfqStatus.AWARDED;
    }

    public void cancel() {
        if (status == RfqStatus.AWARDED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION, "An awarded RFQ cannot be cancelled");
        }
        this.status = RfqStatus.CANCELLED;
    }
}
