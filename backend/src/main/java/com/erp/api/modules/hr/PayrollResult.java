package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "hr_payroll_results", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_pay_res_run_emp", columnNames = {"run_id", "employee_id"})
}, indexes = {
        @Index(name = "ix_hr_pay_res_emp", columnList = "employee_id")
})
public class PayrollResult extends AuditableEntity {
    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(name = "department_id")
    private Long departmentId;

    @Column(name = "cost_centre", length = 30)
    private String costCentre;

    @Enumerated(EnumType.STRING)
    @Column(name = "pay_method", nullable = false, length = 10)
    private PayMethod payMethod = PayMethod.Bank;

    @Column(name = "calendar_days", nullable = false, precision = 7, scale = 2)
    private BigDecimal calendarDays = BigDecimal.ZERO;

    @Column(name = "paid_days", nullable = false, precision = 7, scale = 2)
    private BigDecimal paidDays = BigDecimal.ZERO;

    @Column(name = "unpaid_days", nullable = false, precision = 7, scale = 2)
    private BigDecimal unpaidDays = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal earnings = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal deductions = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal net = BigDecimal.ZERO;

    @Column(name = "gosi_base", nullable = false, precision = 18, scale = 2)
    private BigDecimal gosiBase = BigDecimal.ZERO;

    @Column(name = "employee_gosi", nullable = false, precision = 18, scale = 2)
    private BigDecimal employeeGosi = BigDecimal.ZERO;

    @Column(name = "employer_gosi", nullable = false, precision = 18, scale = 2)
    private BigDecimal employerGosi = BigDecimal.ZERO;

    @Column(name = "eosb_accrual", nullable = false, precision = 18, scale = 2)
    private BigDecimal eosbAccrual = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PayrollResultStatus status = PayrollResultStatus.Ok;

    @Column(length = 500)
    private String message;

    public long getRunId() { return runId; }
    public void setRunId(long runId) { this.runId = runId; }
    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public Long getDepartmentId() { return departmentId; }
    public void setDepartmentId(Long departmentId) { this.departmentId = departmentId; }
    public String getCostCentre() { return costCentre; }
    public void setCostCentre(String costCentre) { this.costCentre = costCentre; }
    public PayMethod getPayMethod() { return payMethod; }
    public void setPayMethod(PayMethod payMethod) { this.payMethod = payMethod; }
    public BigDecimal getCalendarDays() { return calendarDays; }
    public void setCalendarDays(BigDecimal calendarDays) { this.calendarDays = calendarDays; }
    public BigDecimal getPaidDays() { return paidDays; }
    public void setPaidDays(BigDecimal paidDays) { this.paidDays = paidDays; }
    public BigDecimal getUnpaidDays() { return unpaidDays; }
    public void setUnpaidDays(BigDecimal unpaidDays) { this.unpaidDays = unpaidDays; }
    public BigDecimal getEarnings() { return earnings; }
    public void setEarnings(BigDecimal earnings) { this.earnings = earnings; }
    public BigDecimal getDeductions() { return deductions; }
    public void setDeductions(BigDecimal deductions) { this.deductions = deductions; }
    public BigDecimal getNet() { return net; }
    public void setNet(BigDecimal net) { this.net = net; }
    public BigDecimal getGosiBase() { return gosiBase; }
    public void setGosiBase(BigDecimal gosiBase) { this.gosiBase = gosiBase; }
    public BigDecimal getEmployeeGosi() { return employeeGosi; }
    public void setEmployeeGosi(BigDecimal employeeGosi) { this.employeeGosi = employeeGosi; }
    public BigDecimal getEmployerGosi() { return employerGosi; }
    public void setEmployerGosi(BigDecimal employerGosi) { this.employerGosi = employerGosi; }
    public BigDecimal getEosbAccrual() { return eosbAccrual; }
    public void setEosbAccrual(BigDecimal eosbAccrual) { this.eosbAccrual = eosbAccrual; }
    public PayrollResultStatus getStatus() { return status; }
    public void setStatus(PayrollResultStatus status) { this.status = status; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
