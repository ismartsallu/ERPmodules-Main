package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "ar_disputes", indexes = {
        @Index(name = "ix_ar_disputes_txn_st", columnList = "transaction_id, status")
})
public class ArDispute extends AuditableEntity {
    @Column(name = "transaction_id", nullable = false)
    private long transactionId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(nullable = false, length = 30)
    private String category = "";

    @Column(nullable = false, length = 1000)
    private String reason = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArDisputeStatus status = ArDisputeStatus.Open;

    @Column(length = 1000)
    private String resolution;

    @Column(name = "credit_memo_id")
    private Long creditMemoId;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    public long getTransactionId() { return transactionId; }
    public void setTransactionId(long transactionId) { this.transactionId = transactionId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public ArDisputeStatus getStatus() { return status; }
    public void setStatus(ArDisputeStatus status) { this.status = status; }
    public String getResolution() { return resolution; }
    public void setResolution(String resolution) { this.resolution = resolution; }
    public Long getCreditMemoId() { return creditMemoId; }
    public void setCreditMemoId(Long creditMemoId) { this.creditMemoId = creditMemoId; }
    public Long getResolvedBy() { return resolvedBy; }
    public void setResolvedBy(Long resolvedBy) { this.resolvedBy = resolvedBy; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
}
