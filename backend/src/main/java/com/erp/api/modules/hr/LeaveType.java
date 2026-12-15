package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "hr_leave_types", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_leave_types_code", columnNames = "code")
})
public class LeaveType extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "name_ar", length = 100)
    private String nameAr;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LeaveKind kind = LeaveKind.Annual;

    @Column(name = "pay_percent", nullable = false, precision = 7, scale = 2)
    private BigDecimal payPercent = BigDecimal.valueOf(100);

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LeaveAccrual accrual = LeaveAccrual.None;

    @Column(name = "days_per_year", nullable = false, precision = 7, scale = 2)
    private BigDecimal daysPerYear = BigDecimal.ZERO;

    @Column(name = "senior_days_per_year", nullable = false, precision = 7, scale = 2)
    private BigDecimal seniorDaysPerYear = BigDecimal.ZERO;

    @Column(name = "senior_after_years", nullable = false)
    private int seniorAfterYears = 5;

    @Column(name = "max_carry_forward", nullable = false, precision = 7, scale = 2)
    private BigDecimal maxCarryForward = BigDecimal.ZERO;

    @Column(name = "counts_calendar_days", nullable = false)
    private boolean countsCalendarDays;

    @Column(name = "requires_attachment", nullable = false)
    private boolean requiresAttachment;

    @Column(name = "allow_negative", nullable = false)
    private boolean allowNegative;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameAr() { return nameAr; }
    public void setNameAr(String nameAr) { this.nameAr = nameAr; }
    public LeaveKind getKind() { return kind; }
    public void setKind(LeaveKind kind) { this.kind = kind; }
    public BigDecimal getPayPercent() { return payPercent; }
    public void setPayPercent(BigDecimal payPercent) { this.payPercent = payPercent; }
    public LeaveAccrual getAccrual() { return accrual; }
    public void setAccrual(LeaveAccrual accrual) { this.accrual = accrual; }
    public BigDecimal getDaysPerYear() { return daysPerYear; }
    public void setDaysPerYear(BigDecimal daysPerYear) { this.daysPerYear = daysPerYear; }
    public BigDecimal getSeniorDaysPerYear() { return seniorDaysPerYear; }
    public void setSeniorDaysPerYear(BigDecimal seniorDaysPerYear) { this.seniorDaysPerYear = seniorDaysPerYear; }
    public int getSeniorAfterYears() { return seniorAfterYears; }
    public void setSeniorAfterYears(int seniorAfterYears) { this.seniorAfterYears = seniorAfterYears; }
    public BigDecimal getMaxCarryForward() { return maxCarryForward; }
    public void setMaxCarryForward(BigDecimal maxCarryForward) { this.maxCarryForward = maxCarryForward; }
    public boolean isCountsCalendarDays() { return countsCalendarDays; }
    public void setCountsCalendarDays(boolean countsCalendarDays) { this.countsCalendarDays = countsCalendarDays; }
    public boolean isRequiresAttachment() { return requiresAttachment; }
    public void setRequiresAttachment(boolean requiresAttachment) { this.requiresAttachment = requiresAttachment; }
    public boolean isAllowNegative() { return allowNegative; }
    public void setAllowNegative(boolean allowNegative) { this.allowNegative = allowNegative; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
