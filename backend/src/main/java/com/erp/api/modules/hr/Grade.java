package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "hr_grades", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_grades_code", columnNames = "code")
})
public class Grade extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "min_salary", nullable = false, precision = 18, scale = 2)
    private BigDecimal minSalary = BigDecimal.ZERO;

    @Column(name = "max_salary", nullable = false, precision = 18, scale = 2)
    private BigDecimal maxSalary = BigDecimal.ZERO;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public BigDecimal getMinSalary() { return minSalary; }
    public void setMinSalary(BigDecimal minSalary) { this.minSalary = minSalary; }
    public BigDecimal getMaxSalary() { return maxSalary; }
    public void setMaxSalary(BigDecimal maxSalary) { this.maxSalary = maxSalary; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
