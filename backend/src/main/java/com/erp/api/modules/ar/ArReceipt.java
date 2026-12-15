package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ar_receipts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_receipts_num", columnNames = "number")
}, indexes = {
        @Index(name = "ix_ar_receipts_cust_status", columnList = "customer_id, status"),
        @Index(name = "ix_ar_receipts_bank_date", columnList = "bank_account_id, receipt_date")
})
public class ArReceipt extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "customer_site_id")
    private Long customerSiteId;

    @Column(name = "bank_account_id", nullable = false)
    private long bankAccountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArReceiptMethod method = ArReceiptMethod.BankTransfer;

    @Column(name = "receipt_date", nullable = false)
    private LocalDate receiptDate;

    @Column(name = "gl_date", nullable = false)
    private LocalDate glDate;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "amount_applied", nullable = false, precision = 18, scale = 2)
    private BigDecimal amountApplied = BigDecimal.ZERO;

    @Column(length = 100)
    private String reference;

    @Column(length = 500)
    private String comments;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArReceiptStatus status = ArReceiptStatus.Confirmed;

    @Column(name = "reversal_reason", length = 500)
    private String reversalReason;

    @Column(name = "reversal_date")
    private LocalDate reversalDate;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    @Column(name = "reversal_journal_id")
    private Long reversalJournalId;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public Long getCustomerSiteId() { return customerSiteId; }
    public void setCustomerSiteId(Long customerSiteId) { this.customerSiteId = customerSiteId; }
    public long getBankAccountId() { return bankAccountId; }
    public void setBankAccountId(long bankAccountId) { this.bankAccountId = bankAccountId; }
    public ArReceiptMethod getMethod() { return method; }
    public void setMethod(ArReceiptMethod method) { this.method = method; }
    public LocalDate getReceiptDate() { return receiptDate; }
    public void setReceiptDate(LocalDate receiptDate) { this.receiptDate = receiptDate; }
    public LocalDate getGlDate() { return glDate; }
    public void setGlDate(LocalDate glDate) { this.glDate = glDate; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public BigDecimal getAmountApplied() { return amountApplied; }
    public void setAmountApplied(BigDecimal amountApplied) { this.amountApplied = amountApplied; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getComments() { return comments; }
    public void setComments(String comments) { this.comments = comments; }
    public ArReceiptStatus getStatus() { return status; }
    public void setStatus(ArReceiptStatus status) { this.status = status; }
    public String getReversalReason() { return reversalReason; }
    public void setReversalReason(String reversalReason) { this.reversalReason = reversalReason; }
    public LocalDate getReversalDate() { return reversalDate; }
    public void setReversalDate(LocalDate reversalDate) { this.reversalDate = reversalDate; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
    public Long getReversalJournalId() { return reversalJournalId; }
    public void setReversalJournalId(Long reversalJournalId) { this.reversalJournalId = reversalJournalId; }
}
