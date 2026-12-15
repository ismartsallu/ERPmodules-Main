package com.erp.api.modules.org;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "org_exchange_rates", uniqueConstraints = {
        @UniqueConstraint(name = "uq_org_exchange_rate", columnNames = {"from_currency", "to_currency", "rate_type", "rate_date"})
})
public class ExchangeRate extends AuditableEntity {
    @Column(name = "from_currency", nullable = false, length = 3)
    private String fromCurrency = "";

    @Column(name = "to_currency", nullable = false, length = 3)
    private String toCurrency = "";

    @Column(name = "rate_type", nullable = false, length = 20)
    private String rateType = "CORPORATE";

    @Column(name = "rate_date", nullable = false)
    private LocalDate rateDate;

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    public String getFromCurrency() { return fromCurrency; }
    public void setFromCurrency(String fromCurrency) { this.fromCurrency = fromCurrency; }
    public String getToCurrency() { return toCurrency; }
    public void setToCurrency(String toCurrency) { this.toCurrency = toCurrency; }
    public String getRateType() { return rateType; }
    public void setRateType(String rateType) { this.rateType = rateType; }
    public LocalDate getRateDate() { return rateDate; }
    public void setRateDate(LocalDate rateDate) { this.rateDate = rateDate; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
}
