package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "hr_payroll_entries", indexes = {
        @Index(name = "ix_hr_pay_ent_per_emp", columnList = "period_id, employee_id")
})
public class PayrollEntry extends AuditableEntity {
    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(name = "period_id", nullable = false)
    private long periodId;

    @Column(name = "component_id", nullable = false)
    private long componentId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(length = 200)
    private String note;

    @Column(name = "loan_id")
    private Long loanId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PayrollEntryStatus status = PayrollEntryStatus.Open;

    @Column(name = "payroll_run_id")
    private Long payrollRunId;

    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public long getComponentId() { return componentId; }
    public void setComponentId(long componentId) { this.componentId = componentId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public Long getLoanId() { return loanId; }
    public void setLoanId(Long loanId) { this.loanId = loanId; }
    public PayrollEntryStatus getStatus() { return status; }
    public void setStatus(PayrollEntryStatus status) { this.status = status; }
    public Long getPayrollRunId() { return payrollRunId; }
    public void setPayrollRunId(Long payrollRunId) { this.payrollRunId = payrollRunId; }
}
