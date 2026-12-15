package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ar_applications", indexes = {
        @Index(name = "ix_ar_app_receipt", columnList = "receipt_id"),
        @Index(name = "ix_ar_app_credit_memo", columnList = "credit_memo_id"),
        @Index(name = "ix_ar_app_txn", columnList = "applied_to_transaction_id")
})
public class ArApplication extends AuditableEntity {
    @Column(name = "receipt_id")
    private Long receiptId;

    @Column(name = "credit_memo_id")
    private Long creditMemoId;

    @Column(name = "applied_to_transaction_id")
    private Long appliedToTransactionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArApplicationKind kind = ArApplicationKind.Invoice;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "exchange_gain_loss", nullable = false, precision = 18, scale = 2)
    private BigDecimal exchangeGainLoss = BigDecimal.ZERO;

    @Column(name = "gl_date", nullable = false)
    private LocalDate glDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArApplicationStatus status = ArApplicationStatus.Applied;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    @Column(name = "reversal_journal_id")
    private Long reversalJournalId;

    public Long getReceiptId() { return receiptId; }
    public void setReceiptId(Long receiptId) { this.receiptId = receiptId; }
    public Long getCreditMemoId() { return creditMemoId; }
    public void setCreditMemoId(Long creditMemoId) { this.creditMemoId = creditMemoId; }
    public Long getAppliedToTransactionId() { return appliedToTransactionId; }
    public void setAppliedToTransactionId(Long appliedToTransactionId) { this.appliedToTransactionId = appliedToTransactionId; }
    public ArApplicationKind getKind() { return kind; }
    public void setKind(ArApplicationKind kind) { this.kind = kind; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public BigDecimal getExchangeGainLoss() { return exchangeGainLoss; }
    public void setExchangeGainLoss(BigDecimal exchangeGainLoss) { this.exchangeGainLoss = exchangeGainLoss; }
    public LocalDate getGlDate() { return glDate; }
    public void setGlDate(LocalDate glDate) { this.glDate = glDate; }
    public ArApplicationStatus getStatus() { return status; }
    public void setStatus(ArApplicationStatus status) { this.status = status; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
    public Long getReversalJournalId() { return reversalJournalId; }
    public void setReversalJournalId(Long reversalJournalId) { this.reversalJournalId = reversalJournalId; }
}
