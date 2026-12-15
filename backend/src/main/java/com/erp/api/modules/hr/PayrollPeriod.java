package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "hr_payroll_periods", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_pay_per_ym", columnNames = {"period_year", "period_month"})
})
public class PayrollPeriod extends AuditableEntity {
    @Column(name = "period_year", nullable = false)
    @JsonProperty("year")
    private int year;

    @Column(name = "period_month", nullable = false)
    @JsonProperty("month")
    private int month;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "pay_date", nullable = false)
    private LocalDate payDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PayrollPeriodStatus status = PayrollPeriodStatus.Open;

    @JsonProperty("year")
    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }
    @JsonProperty("month")
    public int getMonth() { return month; }
    public void setMonth(int month) { this.month = month; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public LocalDate getPayDate() { return payDate; }
    public void setPayDate(LocalDate payDate) { this.payDate = payDate; }
    public PayrollPeriodStatus getStatus() { return status; }
    public void setStatus(PayrollPeriodStatus status) { this.status = status; }
}
