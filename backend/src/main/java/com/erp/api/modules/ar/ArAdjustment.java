package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ar_adjustments", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_adj_number", columnNames = "number")
}, indexes = {
        @Index(name = "ix_ar_adj_txn", columnList = "transaction_id")
})
public class ArAdjustment extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "transaction_id", nullable = false)
    private long transactionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArAdjustmentType type = ArAdjustmentType.WriteOff;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(nullable = false, length = 500)
    private String reason = "";

    @Column(name = "account_id", nullable = false)
    private long accountId;

    @Column(name = "gl_date", nullable = false)
    private LocalDate glDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArAdjustmentStatus status = ArAdjustmentStatus.Pending;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getTransactionId() { return transactionId; }
    public void setTransactionId(long transactionId) { this.transactionId = transactionId; }
    public ArAdjustmentType getType() { return type; }
    public void setType(ArAdjustmentType type) { this.type = type; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public long getAccountId() { return accountId; }
    public void setAccountId(long accountId) { this.accountId = accountId; }
    public LocalDate getGlDate() { return glDate; }
    public void setGlDate(LocalDate glDate) { this.glDate = glDate; }
    public ArAdjustmentStatus getStatus() { return status; }
    public void setStatus(ArAdjustmentStatus status) { this.status = status; }
    public Long getApprovedBy() { return approvedBy; }
    public void setApprovedBy(Long approvedBy) { this.approvedBy = approvedBy; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
}
