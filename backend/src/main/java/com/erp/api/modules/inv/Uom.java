package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "inv_uoms", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_uoms_code", columnNames = "code")
})
public class Uom extends AuditableEntity {
    @Column(nullable = false, length = 10)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "class_id", nullable = false)
    private long classId;

    @Column(name = "rate_to_base", nullable = false, precision = 28, scale = 10)
    private BigDecimal rateToBase = BigDecimal.ONE;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public long getClassId() { return classId; }
    public void setClassId(long classId) { this.classId = classId; }
    public BigDecimal getRateToBase() { return rateToBase; }
    public void setRateToBase(BigDecimal rateToBase) { this.rateToBase = rateToBase; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
