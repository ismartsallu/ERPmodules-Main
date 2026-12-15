package com.erp.api.modules.tax;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "tax_rates", indexes = {
        @Index(name = "ix_tax_rates_code_from", columnList = "tax_code_id, effective_from", unique = true)
})
public class TaxRate extends AuditableEntity {
    @Column(name = "tax_code_id", nullable = false)
    private long taxCodeId;

    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal rate = BigDecimal.ZERO;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    public long getTaxCodeId() { return taxCodeId; }
    public void setTaxCodeId(long taxCodeId) { this.taxCodeId = taxCodeId; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDate effectiveTo) { this.effectiveTo = effectiveTo; }
}
