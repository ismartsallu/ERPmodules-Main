package com.erp.api.modules.org;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "org_accounting_periods", uniqueConstraints = {
        @UniqueConstraint(name = "uq_org_period_cal_yr_num", columnNames = {"calendar_id", "fiscal_year", "period_num"})
})
public class AccountingPeriod extends AuditableEntity {
    @Column(name = "calendar_id", nullable = false)
    private Long calendarId;

    @Column(name = "fiscal_year", nullable = false)
    private int fiscalYear;

    @Column(name = "period_num", nullable = false)
    private int periodNum;

    @Column(nullable = false, length = 20)
    private String name = "";

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "is_adjustment", nullable = false)
    @JsonProperty("isAdjustment")
    private boolean isAdjustment = false;

    public Long getCalendarId() { return calendarId; }
    public void setCalendarId(Long calendarId) { this.calendarId = calendarId; }
    public int getFiscalYear() { return fiscalYear; }
    public void setFiscalYear(int fiscalYear) { this.fiscalYear = fiscalYear; }
    public int getPeriodNum() { return periodNum; }
    public void setPeriodNum(int periodNum) { this.periodNum = periodNum; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    @JsonProperty("isAdjustment")
    public boolean isAdjustment() { return isAdjustment; }
    public void setAdjustment(boolean adjustment) { isAdjustment = adjustment; }
}
