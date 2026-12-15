package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "ap_payment_void_info", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ap_pay_void_pay", columnNames = "payment_id")
})
public class ApPaymentVoidInfo extends AuditableEntity {
    @Column(name = "payment_id", nullable = false)
    private long paymentId;

    @Column(name = "void_date", nullable = false)
    private LocalDate voidDate;

    @Column(nullable = false, length = 400)
    private String reason = "";

    public long getPaymentId() { return paymentId; }
    public void setPaymentId(long paymentId) { this.paymentId = paymentId; }
    public LocalDate getVoidDate() { return voidDate; }
    public void setVoidDate(LocalDate voidDate) { this.voidDate = voidDate; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
