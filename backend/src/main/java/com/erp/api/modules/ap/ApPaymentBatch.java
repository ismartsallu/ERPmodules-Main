package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "ap_payment_batches", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ap_pay_batches_num", columnNames = "number")
})
public class ApPaymentBatch extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "bank_account_id", nullable = false)
    private long bankAccountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method = PaymentMethod.BankTransfer;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "pay_through_date", nullable = false)
    private LocalDate payThroughDate;

    @Column(name = "supplier_id")
    private Long supplierId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentBatchStatus status = PaymentBatchStatus.Selected;

    @Column(name = "file_name", length = 120)
    private String fileName;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getBankAccountId() { return bankAccountId; }
    public void setBankAccountId(long bankAccountId) { this.bankAccountId = bankAccountId; }
    public PaymentMethod getMethod() { return method; }
    public void setMethod(PaymentMethod method) { this.method = method; }
    public LocalDate getPaymentDate() { return paymentDate; }
    public void setPaymentDate(LocalDate paymentDate) { this.paymentDate = paymentDate; }
    public LocalDate getPayThroughDate() { return payThroughDate; }
    public void setPayThroughDate(LocalDate payThroughDate) { this.payThroughDate = payThroughDate; }
    public Long getSupplierId() { return supplierId; }
    public void setSupplierId(Long supplierId) { this.supplierId = supplierId; }
    public PaymentBatchStatus getStatus() { return status; }
    public void setStatus(PaymentBatchStatus status) { this.status = status; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
}
