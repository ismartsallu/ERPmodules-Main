package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ar_payment_plans", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_pay_plan_num", columnNames = "number")
}, indexes = {
        @Index(name = "ix_ar_pay_plan_cust_st", columnList = "customer_id, status")
})
public class ArPaymentPlan extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "customer_id", nullable = false)
    private long customerId;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(name = "total_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentPlanStatus status = PaymentPlanStatus.Active;

    @Column(length = 1000)
    private String notes;

    @Column(name = "transaction_ids", length = 2000)
    private String transactionIds;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getCustomerId() { return customerId; }
    public void setCustomerId(long customerId) { this.customerId = customerId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public PaymentPlanStatus getStatus() { return status; }
    public void setStatus(PaymentPlanStatus status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getTransactionIds() { return transactionIds; }
    public void setTransactionIds(String transactionIds) { this.transactionIds = transactionIds; }
}
