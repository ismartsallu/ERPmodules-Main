package com.erp.api.modules.tax;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "tax_wht_rates", indexes = {
        @Index(name = "ix_tax_wht_srv_res_from", columnList = "service_type, residency, effective_from", unique = true)
})
public class WhtRate extends AuditableEntity {
    @Column(name = "service_type", nullable = false, length = 100)
    private String serviceType = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Residency residency = Residency.NonResident;

    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal rate = BigDecimal.ZERO;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    public String getServiceType() { return serviceType; }
    public void setServiceType(String serviceType) { this.serviceType = serviceType; }
    public Residency getResidency() { return residency; }
    public void setResidency(Residency residency) { this.residency = residency; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDate effectiveTo) { this.effectiveTo = effectiveTo; }
}
