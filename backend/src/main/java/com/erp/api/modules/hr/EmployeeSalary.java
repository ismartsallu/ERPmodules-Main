package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "hr_employee_salaries", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_emp_sal_eff", columnNames = {"employee_id", "component_id", "effective_from"})
})
public class EmployeeSalary extends AuditableEntity {
    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(name = "component_id", nullable = false)
    private long componentId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(length = 200)
    private String reason;

    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public long getComponentId() { return componentId; }
    public void setComponentId(long componentId) { this.componentId = componentId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDate effectiveTo) { this.effectiveTo = effectiveTo; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
