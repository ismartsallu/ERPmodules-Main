package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "po_quotes", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_quotes_rfq_sup", columnNames = {"rfq_id", "supplier_id"})
})
public class Quote extends AuditableEntity {
    @Column(name = "rfq_id", nullable = false)
    private long rfqId;

    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    @Column(name = "payment_term_id")
    private Long paymentTermId;

    @Column(name = "valid_until", nullable = false)
    private LocalDate validUntil;

    @Column(length = 1000)
    private String notes;

    public long getRfqId() { return rfqId; }
    public void setRfqId(long rfqId) { this.rfqId = rfqId; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public Long getPaymentTermId() { return paymentTermId; }
    public void setPaymentTermId(Long paymentTermId) { this.paymentTermId = paymentTermId; }
    public LocalDate getValidUntil() { return validUntil; }
    public void setValidUntil(LocalDate validUntil) { this.validUntil = validUntil; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
