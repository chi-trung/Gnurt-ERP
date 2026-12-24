package com.gnurt.erp.modules.accounting.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/**
 * Allocation of a payment to a sales invoice or supplier bill (docs/03-database-erd.md V6).
 */
@Entity
@Table(name = "payment_allocations")
public class PaymentAllocation {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @Column(name = "target_type", nullable = false, length = 16)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @Column(name = "allocated_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal allocatedAmount;

    protected PaymentAllocation() {
        // JPA
    }

    public PaymentAllocation(String targetType, UUID targetId, BigDecimal allocatedAmount) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.allocatedAmount = allocatedAmount.setScale(4, RoundingMode.HALF_UP);
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    void attachTo(Payment payment) {
        this.payment = payment;
    }

    public UUID getId() {
        return id;
    }

    public String getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public BigDecimal getAllocatedAmount() {
        return allocatedAmount;
    }
}
