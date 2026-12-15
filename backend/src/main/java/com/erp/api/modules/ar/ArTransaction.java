package com.erp.api.modules.ar;

import com.erp.api.modules.zatca.ZatcaInvoiceKind;
import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "ar_transactions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_txns_number", columnNames = "number")
}, indexes = {
        @Index(name = "ix_ar_txns_cust_status", columnList = "customer_id, status, due_status"),
        @Index(name = "ix_ar_txns_src", columnList = "source, source_id")
})
public class ArTransaction extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Enumerated(EnumType.STRING)
    @Column(name = "txn_class", nullable = false, length = 20)
    @JsonProperty("class")
    private ArTransactionClass txnClass = ArTransactionClass.Invoice;

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(name = "customer_id", nullable = false)
    private long customerId;

    @Column(name = "bill_to_site_id", nullable = false)
    private long billToSiteId;

    @Column(name = "ship_to_site_id")
    private Long shipToSiteId;

    @Column(name = "transaction_date", nullable = false)
    private LocalDate transactionDate;

    @Column(name = "gl_date", nullable = false)
    private LocalDate glDate;

    @Column(name = "supply_date")
    private LocalDate supplyDate;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    @Column(name = "payment_term_id")
    private Long paymentTermId;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "amount_applied", nullable = false, precision = 18, scale = 2)
    private BigDecimal amountApplied = BigDecimal.ZERO;

    @Column(name = "amount_adjusted", nullable = false, precision = 18, scale = 2)
    private BigDecimal amountAdjusted = BigDecimal.ZERO;

    @Column(name = "amount_due", nullable = false, precision = 18, scale = 2)
    private BigDecimal amountDue = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArTransactionStatus status = ArTransactionStatus.Draft;

    @Enumerated(EnumType.STRING)
    @Column(name = "due_status", nullable = false, length = 20)
    private ArDueStatus dueStatus = ArDueStatus.Open;

    @Enumerated(EnumType.STRING)
    @Column(name = "zatca_kind", nullable = false, length = 20)
    private ZatcaInvoiceKind zatcaKind = ZatcaInvoiceKind.Standard;

    @Column(name = "reference_transaction_id")
    private Long referenceTransactionId;

    @Column(name = "credit_reason", length = 500)
    private String creditReason;

    @Column(name = "customer_po", length = 50)
    private String customerPo;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, length = 20)
    private String source = "MANUAL";

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "in_dispute", nullable = false)
    private boolean inDispute;

    @Column(name = "dispute_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal disputeAmount = BigDecimal.ZERO;

    @Column(name = "dispute_reason", length = 500)
    private String disputeReason;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    @Column(name = "completed_at")
    private Instant completedAt;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    @JsonProperty("class")
    public ArTransactionClass getTxnClass() { return txnClass; }
    public void setTxnClass(ArTransactionClass txnClass) { this.txnClass = txnClass; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public long getCustomerId() { return customerId; }
    public void setCustomerId(long customerId) { this.customerId = customerId; }
    public long getBillToSiteId() { return billToSiteId; }
    public void setBillToSiteId(long billToSiteId) { this.billToSiteId = billToSiteId; }
    public Long getShipToSiteId() { return shipToSiteId; }
    public void setShipToSiteId(Long shipToSiteId) { this.shipToSiteId = shipToSiteId; }
    public LocalDate getTransactionDate() { return transactionDate; }
    public void setTransactionDate(LocalDate transactionDate) { this.transactionDate = transactionDate; }
    public LocalDate getGlDate() { return glDate; }
    public void setGlDate(LocalDate glDate) { this.glDate = glDate; }
    public LocalDate getSupplyDate() { return supplyDate; }
    public void setSupplyDate(LocalDate supplyDate) { this.supplyDate = supplyDate; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public Long getPaymentTermId() { return paymentTermId; }
    public void setPaymentTermId(Long paymentTermId) { this.paymentTermId = paymentTermId; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal taxAmount) { this.taxAmount = taxAmount; }
    public BigDecimal getAmountApplied() { return amountApplied; }
    public void setAmountApplied(BigDecimal amountApplied) { this.amountApplied = amountApplied; }
    public BigDecimal getAmountAdjusted() { return amountAdjusted; }
    public void setAmountAdjusted(BigDecimal amountAdjusted) { this.amountAdjusted = amountAdjusted; }
    public BigDecimal getAmountDue() { return amountDue; }
    public void setAmountDue(BigDecimal amountDue) { this.amountDue = amountDue; }
    public ArTransactionStatus getStatus() { return status; }
    public void setStatus(ArTransactionStatus status) { this.status = status; }
    public ArDueStatus getDueStatus() { return dueStatus; }
    public void setDueStatus(ArDueStatus dueStatus) { this.dueStatus = dueStatus; }
    public ZatcaInvoiceKind getZatcaKind() { return zatcaKind; }
    public void setZatcaKind(ZatcaInvoiceKind zatcaKind) { this.zatcaKind = zatcaKind; }
    public Long getReferenceTransactionId() { return referenceTransactionId; }
    public void setReferenceTransactionId(Long referenceTransactionId) { this.referenceTransactionId = referenceTransactionId; }
    public String getCreditReason() { return creditReason; }
    public void setCreditReason(String creditReason) { this.creditReason = creditReason; }
    public String getCustomerPo() { return customerPo; }
    public void setCustomerPo(String customerPo) { this.customerPo = customerPo; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Long getSourceId() { return sourceId; }
    public void setSourceId(Long sourceId) { this.sourceId = sourceId; }
    public boolean isInDispute() { return inDispute; }
    public void setInDispute(boolean inDispute) { this.inDispute = inDispute; }
    public BigDecimal getDisputeAmount() { return disputeAmount; }
    public void setDisputeAmount(BigDecimal disputeAmount) { this.disputeAmount = disputeAmount; }
    public String getDisputeReason() { return disputeReason; }
    public void setDisputeReason(String disputeReason) { this.disputeReason = disputeReason; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
