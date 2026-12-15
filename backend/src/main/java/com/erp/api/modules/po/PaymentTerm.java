package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "po_payment_terms", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_payment_terms_code", columnNames = "code")
})
public class PaymentTerm extends AuditableEntity {
    @Column(nullable = false, length = 20)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "due_days", nullable = false)
    private int dueDays;

    @Column(name = "discount_percent", precision = 5, scale = 2)
    private BigDecimal discountPercent;

    @Column(name = "discount_days")
    private Integer discountDays;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getDueDays() { return dueDays; }
    public void setDueDays(int dueDays) { this.dueDays = dueDays; }
    public BigDecimal getDiscountPercent() { return discountPercent; }
    public void setDiscountPercent(BigDecimal discountPercent) { this.discountPercent = discountPercent; }
    public Integer getDiscountDays() { return discountDays; }
    public void setDiscountDays(Integer discountDays) { this.discountDays = discountDays; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
