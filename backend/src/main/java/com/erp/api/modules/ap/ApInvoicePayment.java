package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ap_invoice_payments", indexes = {
        @Index(name = "ix_ap_ip_pay", columnList = "payment_id"),
        @Index(name = "ix_ap_ip_inv", columnList = "invoice_id")
})
public class ApInvoicePayment extends AuditableEntity {
    @Column(name = "payment_id", nullable = false)
    private long paymentId;

    @Column(name = "invoice_id", nullable = false)
    private long invoiceId;

    @Column(name = "amount_paid", nullable = false, precision = 18, scale = 2)
    private BigDecimal amountPaid = BigDecimal.ZERO;

    @Column(name = "wht_withheld", nullable = false, precision = 18, scale = 2)
    private BigDecimal whtWithheld = BigDecimal.ZERO;

    @Column(name = "discount_taken", nullable = false, precision = 18, scale = 2)
    private BigDecimal discountTaken = BigDecimal.ZERO;

    public long getPaymentId() { return paymentId; }
    public void setPaymentId(long paymentId) { this.paymentId = paymentId; }
    public long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(long invoiceId) { this.invoiceId = invoiceId; }
    public BigDecimal getAmountPaid() { return amountPaid; }
    public void setAmountPaid(BigDecimal amountPaid) { this.amountPaid = amountPaid; }
    public BigDecimal getWhtWithheld() { return whtWithheld; }
    public void setWhtWithheld(BigDecimal whtWithheld) { this.whtWithheld = whtWithheld; }
    public BigDecimal getDiscountTaken() { return discountTaken; }
    public void setDiscountTaken(BigDecimal discountTaken) { this.discountTaken = discountTaken; }
}
