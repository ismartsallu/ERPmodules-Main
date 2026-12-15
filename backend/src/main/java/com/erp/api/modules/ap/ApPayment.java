package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ap_payments", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ap_payments_num", columnNames = "number")
}, indexes = {
        @Index(name = "ix_ap_payments_bank_status", columnList = "bank_account_id, status"),
        @Index(name = "ix_ap_payments_sup_date", columnList = "supplier_id, payment_date")
})
public class ApPayment extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "bank_account_id", nullable = false)
    private long bankAccountId;

    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(name = "supplier_site_id", nullable = false)
    private long supplierSiteId;

    @Column(name = "supplier_bank_account_id")
    private Long supplierBankAccountId;

    @Column(name = "batch_id")
    private Long batchId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method = PaymentMethod.BankTransfer;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "cheque_number", length = 40)
    private String chequeNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApPaymentDocStatus status = ApPaymentDocStatus.Created;

    @Column(name = "cleared_date")
    private LocalDate clearedDate;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    @Column(name = "void_journal_id")
    private Long voidJournalId;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getBankAccountId() { return bankAccountId; }
    public void setBankAccountId(long bankAccountId) { this.bankAccountId = bankAccountId; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public long getSupplierSiteId() { return supplierSiteId; }
    public void setSupplierSiteId(long supplierSiteId) { this.supplierSiteId = supplierSiteId; }
    public Long getSupplierBankAccountId() { return supplierBankAccountId; }
    public void setSupplierBankAccountId(Long supplierBankAccountId) { this.supplierBankAccountId = supplierBankAccountId; }
    public Long getBatchId() { return batchId; }
    public void setBatchId(Long batchId) { this.batchId = batchId; }
    public PaymentMethod getMethod() { return method; }
    public void setMethod(PaymentMethod method) { this.method = method; }
    public LocalDate getPaymentDate() { return paymentDate; }
    public void setPaymentDate(LocalDate paymentDate) { this.paymentDate = paymentDate; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getChequeNumber() { return chequeNumber; }
    public void setChequeNumber(String chequeNumber) { this.chequeNumber = chequeNumber; }
    public ApPaymentDocStatus getStatus() { return status; }
    public void setStatus(ApPaymentDocStatus status) { this.status = status; }
    public LocalDate getClearedDate() { return clearedDate; }
    public void setClearedDate(LocalDate clearedDate) { this.clearedDate = clearedDate; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
    public Long getVoidJournalId() { return voidJournalId; }
    public void setVoidJournalId(Long voidJournalId) { this.voidJournalId = voidJournalId; }
}
