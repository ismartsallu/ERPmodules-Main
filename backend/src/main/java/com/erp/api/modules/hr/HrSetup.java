package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "hr_setups", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_setups_le", columnNames = "legal_entity_id")
})
public class HrSetup extends AuditableEntity {
    @Column(name = "legal_entity_id", nullable = false)
    private long legalEntityId;

    @Column(name = "payroll_payable_account_id", nullable = false)
    private long payrollPayableAccountId;

    @Column(name = "default_expense_account_id", nullable = false)
    private long defaultExpenseAccountId;

    @Column(name = "gosi_payable_account_id", nullable = false)
    private long gosiPayableAccountId;

    @Column(name = "gosi_expense_account_id", nullable = false)
    private long gosiExpenseAccountId;

    @Column(name = "eosb_expense_account_id", nullable = false)
    private long eosbExpenseAccountId;

    @Column(name = "eosb_provision_account_id", nullable = false)
    private long eosbProvisionAccountId;

    @Column(name = "payroll_bank_account_id")
    private Long payrollBankAccountId;

    @Column(name = "standard_hours_per_day", nullable = false)
    private int standardHoursPerDay = 8;

    @Column(name = "overtime_on_basic_only", nullable = false)
    private boolean overtimeOnBasicOnly = true;

    @Column(name = "workday_overtime_multiplier", nullable = false, precision = 7, scale = 4)
    private BigDecimal workdayOvertimeMultiplier = new BigDecimal("1.5000");

    @Column(name = "weekend_overtime_multiplier", nullable = false, precision = 7, scale = 4)
    private BigDecimal weekendOvertimeMultiplier = new BigDecimal("1.5000");

    @Column(name = "holiday_overtime_multiplier", nullable = false, precision = 7, scale = 4)
    private BigDecimal holidayOvertimeMultiplier = new BigDecimal("1.5000");

    @Column(name = "month_days_basis", nullable = false)
    private int monthDaysBasis = 30;

    @Column(name = "gosi_saudi_employee_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal gosiSaudiEmployeePercent = new BigDecimal("9.7500");

    @Column(name = "gosi_saudi_employer_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal gosiSaudiEmployerPercent = new BigDecimal("11.7500");

    @Column(name = "gosi_non_saudi_employee_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal gosiNonSaudiEmployeePercent = BigDecimal.ZERO;

    @Column(name = "gosi_non_saudi_employer_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal gosiNonSaudiEmployerPercent = new BigDecimal("2.0000");

    @Column(name = "gosi_min_base", nullable = false, precision = 18, scale = 2)
    private BigDecimal gosiMinBase = new BigDecimal("1500.00");

    @Column(name = "gosi_max_base", nullable = false, precision = 18, scale = 2)
    private BigDecimal gosiMaxBase = new BigDecimal("45000.00");

    @Column(name = "mol_establishment_id", length = 30)
    private String molEstablishmentId;

    @Column(name = "employer_bank_code", length = 10)
    private String employerBankCode;

    public long getLegalEntityId() { return legalEntityId; }
    public void setLegalEntityId(long legalEntityId) { this.legalEntityId = legalEntityId; }
    public long getPayrollPayableAccountId() { return payrollPayableAccountId; }
    public void setPayrollPayableAccountId(long payrollPayableAccountId) { this.payrollPayableAccountId = payrollPayableAccountId; }
    public long getDefaultExpenseAccountId() { return defaultExpenseAccountId; }
    public void setDefaultExpenseAccountId(long defaultExpenseAccountId) { this.defaultExpenseAccountId = defaultExpenseAccountId; }
    public long getGosiPayableAccountId() { return gosiPayableAccountId; }
    public void setGosiPayableAccountId(long gosiPayableAccountId) { this.gosiPayableAccountId = gosiPayableAccountId; }
    public long getGosiExpenseAccountId() { return gosiExpenseAccountId; }
    public void setGosiExpenseAccountId(long gosiExpenseAccountId) { this.gosiExpenseAccountId = gosiExpenseAccountId; }
    public long getEosbExpenseAccountId() { return eosbExpenseAccountId; }
    public void setEosbExpenseAccountId(long eosbExpenseAccountId) { this.eosbExpenseAccountId = eosbExpenseAccountId; }
    public long getEosbProvisionAccountId() { return eosbProvisionAccountId; }
    public void setEosbProvisionAccountId(long eosbProvisionAccountId) { this.eosbProvisionAccountId = eosbProvisionAccountId; }
    public Long getPayrollBankAccountId() { return payrollBankAccountId; }
    public void setPayrollBankAccountId(Long payrollBankAccountId) { this.payrollBankAccountId = payrollBankAccountId; }
    public int getStandardHoursPerDay() { return standardHoursPerDay; }
    public void setStandardHoursPerDay(int standardHoursPerDay) { this.standardHoursPerDay = standardHoursPerDay; }
    public boolean isOvertimeOnBasicOnly() { return overtimeOnBasicOnly; }
    public void setOvertimeOnBasicOnly(boolean overtimeOnBasicOnly) { this.overtimeOnBasicOnly = overtimeOnBasicOnly; }
    public BigDecimal getWorkdayOvertimeMultiplier() { return workdayOvertimeMultiplier; }
    public void setWorkdayOvertimeMultiplier(BigDecimal workdayOvertimeMultiplier) { this.workdayOvertimeMultiplier = workdayOvertimeMultiplier; }
    public BigDecimal getWeekendOvertimeMultiplier() { return weekendOvertimeMultiplier; }
    public void setWeekendOvertimeMultiplier(BigDecimal weekendOvertimeMultiplier) { this.weekendOvertimeMultiplier = weekendOvertimeMultiplier; }
    public BigDecimal getHolidayOvertimeMultiplier() { return holidayOvertimeMultiplier; }
    public void setHolidayOvertimeMultiplier(BigDecimal holidayOvertimeMultiplier) { this.holidayOvertimeMultiplier = holidayOvertimeMultiplier; }
    public int getMonthDaysBasis() { return monthDaysBasis; }
    public void setMonthDaysBasis(int monthDaysBasis) { this.monthDaysBasis = monthDaysBasis; }
    public BigDecimal getGosiSaudiEmployeePercent() { return gosiSaudiEmployeePercent; }
    public void setGosiSaudiEmployeePercent(BigDecimal gosiSaudiEmployeePercent) { this.gosiSaudiEmployeePercent = gosiSaudiEmployeePercent; }
    public BigDecimal getGosiSaudiEmployerPercent() { return gosiSaudiEmployerPercent; }
    public void setGosiSaudiEmployerPercent(BigDecimal gosiSaudiEmployerPercent) { this.gosiSaudiEmployerPercent = gosiSaudiEmployerPercent; }
    public BigDecimal getGosiNonSaudiEmployeePercent() { return gosiNonSaudiEmployeePercent; }
    public void setGosiNonSaudiEmployeePercent(BigDecimal gosiNonSaudiEmployeePercent) { this.gosiNonSaudiEmployeePercent = gosiNonSaudiEmployeePercent; }
    public BigDecimal getGosiNonSaudiEmployerPercent() { return gosiNonSaudiEmployerPercent; }
    public void setGosiNonSaudiEmployerPercent(BigDecimal gosiNonSaudiEmployerPercent) { this.gosiNonSaudiEmployerPercent = gosiNonSaudiEmployerPercent; }
    public BigDecimal getGosiMinBase() { return gosiMinBase; }
    public void setGosiMinBase(BigDecimal gosiMinBase) { this.gosiMinBase = gosiMinBase; }
    public BigDecimal getGosiMaxBase() { return gosiMaxBase; }
    public void setGosiMaxBase(BigDecimal gosiMaxBase) { this.gosiMaxBase = gosiMaxBase; }
    public String getMolEstablishmentId() { return molEstablishmentId; }
    public void setMolEstablishmentId(String molEstablishmentId) { this.molEstablishmentId = molEstablishmentId; }
    public String getEmployerBankCode() { return employerBankCode; }
    public void setEmployerBankCode(String employerBankCode) { this.employerBankCode = employerBankCode; }
}
