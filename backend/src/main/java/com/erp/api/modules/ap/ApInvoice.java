package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ap_invoices", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ap_invoices_num", columnNames = "number")
}, indexes = {
        @Index(name = "ix_ap_invoices_ou_status", columnList = "operating_unit_id, status"),
        @Index(name = "ix_ap_invoices_sup_gldate", columnList = "supplier_id, gl_date"),
        @Index(name = "ix_ap_invoices_sup_invnum", columnList = "supplier_id, supplier_invoice_number")
})
public class ApInvoice extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApInvoiceType type = ApInvoiceType.Standard;

    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(name = "supplier_site_id", nullable = false)
    private long supplierSiteId;

    @Column(name = "po_id")
    private Long poId;

    @Column(name = "supplier_invoice_number", nullable = false, length = 60)
    private String supplierInvoiceNumber = "";

    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "gl_date", nullable = false)
    private LocalDate glDate;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    @Column(name = "payment_term_id")
    private Long paymentTermId;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "discount_date")
    private LocalDate discountDate;

    @Column(name = "discount_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "wht_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal whtAmount = BigDecimal.ZERO;

    @Column(name = "amount_paid", nullable = false, precision = 18, scale = 2)
    private BigDecimal amountPaid = BigDecimal.ZERO;

    @Column(name = "prepayment_applied", nullable = false, precision = 18, scale = 2)
    private BigDecimal prepaymentApplied = BigDecimal.ZERO;

    @Column(name = "liability_account_id")
    private Long liabilityAccountId;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApInvoiceStatus status = ApInvoiceStatus.Draft;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 20)
    private ApApprovalStatus approvalStatus = ApApprovalStatus.NotRequired;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    private ApPaymentStatus paymentStatus = ApPaymentStatus.Unpaid;

    @Column(name = "has_open_holds", nullable = false)
    private boolean hasOpenHolds;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    @Column(name = "source_receiving_txn_id")
    private Long sourceReceivingTxnId;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public ApInvoiceType getType() { return type; }
    public void setType(ApInvoiceType type) { this.type = type; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public long getSupplierSiteId() { return supplierSiteId; }
    public void setSupplierSiteId(long supplierSiteId) { this.supplierSiteId = supplierSiteId; }
    public Long getPoId() { return poId; }
    public void setPoId(Long poId) { this.poId = poId; }
    public String getSupplierInvoiceNumber() { return supplierInvoiceNumber; }
    public void setSupplierInvoiceNumber(String supplierInvoiceNumber) { this.supplierInvoiceNumber = supplierInvoiceNumber; }
    public LocalDate getInvoiceDate() { return invoiceDate; }
    public void setInvoiceDate(LocalDate invoiceDate) { this.invoiceDate = invoiceDate; }
    public LocalDate getGlDate() { return glDate; }
    public void setGlDate(LocalDate glDate) { this.glDate = glDate; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public Long getPaymentTermId() { return paymentTermId; }
    public void setPaymentTermId(Long paymentTermId) { this.paymentTermId = paymentTermId; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public LocalDate getDiscountDate() { return discountDate; }
    public void setDiscountDate(LocalDate discountDate) { this.discountDate = discountDate; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal taxAmount) { this.taxAmount = taxAmount; }
    public BigDecimal getWhtAmount() { return whtAmount; }
    public void setWhtAmount(BigDecimal whtAmount) { this.whtAmount = whtAmount; }
    public BigDecimal getAmountPaid() { return amountPaid; }
    public void setAmountPaid(BigDecimal amountPaid) { this.amountPaid = amountPaid; }
    public BigDecimal getPrepaymentApplied() { return prepaymentApplied; }
    public void setPrepaymentApplied(BigDecimal prepaymentApplied) { this.prepaymentApplied = prepaymentApplied; }
    public Long getLiabilityAccountId() { return liabilityAccountId; }
    public void setLiabilityAccountId(Long liabilityAccountId) { this.liabilityAccountId = liabilityAccountId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public ApInvoiceStatus getStatus() { return status; }
    public void setStatus(ApInvoiceStatus status) { this.status = status; }
    public ApApprovalStatus getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(ApApprovalStatus approvalStatus) { this.approvalStatus = approvalStatus; }
    public ApPaymentStatus getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(ApPaymentStatus paymentStatus) { this.paymentStatus = paymentStatus; }
    public boolean isHasOpenHolds() { return hasOpenHolds; }
    public void setHasOpenHolds(boolean hasOpenHolds) { this.hasOpenHolds = hasOpenHolds; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
    public Long getSourceReceivingTxnId() { return sourceReceivingTxnId; }
    public void setSourceReceivingTxnId(Long sourceReceivingTxnId) { this.sourceReceivingTxnId = sourceReceivingTxnId; }
}
