package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "hr_payroll_runs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_pay_runs_num", columnNames = "number")
})
public class PayrollRun extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "period_id", nullable = false)
    private long periodId;

    @Column(name = "operating_unit_id")
    private Long operatingUnitId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PayrollRunKind kind = PayrollRunKind.Regular;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PayrollRunStatus status = PayrollRunStatus.Draft;

    @Column(name = "calculated_at")
    private Instant calculatedAt;

    @Column(name = "workflow_instance_id")
    private Long workflowInstanceId;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "journal_id")
    private Long journalId;

    @Column(name = "payment_journal_id")
    private Long paymentJournalId;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    @Column(name = "employee_count", nullable = false)
    private int employeeCount;

    @Column(name = "total_earnings", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalEarnings = BigDecimal.ZERO;

    @Column(name = "total_deductions", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalDeductions = BigDecimal.ZERO;

    @Column(name = "total_net", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalNet = BigDecimal.ZERO;

    @Column(name = "total_employer_gosi", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalEmployerGosi = BigDecimal.ZERO;

    @Column(name = "total_eosb_accrual", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalEosbAccrual = BigDecimal.ZERO;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public Long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(Long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public PayrollRunKind getKind() { return kind; }
    public void setKind(PayrollRunKind kind) { this.kind = kind; }
    public PayrollRunStatus getStatus() { return status; }
    public void setStatus(PayrollRunStatus status) { this.status = status; }
    public Instant getCalculatedAt() { return calculatedAt; }
    public void setCalculatedAt(Instant calculatedAt) { this.calculatedAt = calculatedAt; }
    public Long getWorkflowInstanceId() { return workflowInstanceId; }
    public void setWorkflowInstanceId(Long workflowInstanceId) { this.workflowInstanceId = workflowInstanceId; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
    public Long getJournalId() { return journalId; }
    public void setJournalId(Long journalId) { this.journalId = journalId; }
    public Long getPaymentJournalId() { return paymentJournalId; }
    public void setPaymentJournalId(Long paymentJournalId) { this.paymentJournalId = paymentJournalId; }
    public LocalDate getPaidOn() { return paidOn; }
    public void setPaidOn(LocalDate paidOn) { this.paidOn = paidOn; }
    public int getEmployeeCount() { return employeeCount; }
    public void setEmployeeCount(int employeeCount) { this.employeeCount = employeeCount; }
    public BigDecimal getTotalEarnings() { return totalEarnings; }
    public void setTotalEarnings(BigDecimal totalEarnings) { this.totalEarnings = totalEarnings; }
    public BigDecimal getTotalDeductions() { return totalDeductions; }
    public void setTotalDeductions(BigDecimal totalDeductions) { this.totalDeductions = totalDeductions; }
    public BigDecimal getTotalNet() { return totalNet; }
    public void setTotalNet(BigDecimal totalNet) { this.totalNet = totalNet; }
    public BigDecimal getTotalEmployerGosi() { return totalEmployerGosi; }
    public void setTotalEmployerGosi(BigDecimal totalEmployerGosi) { this.totalEmployerGosi = totalEmployerGosi; }
    public BigDecimal getTotalEosbAccrual() { return totalEosbAccrual; }
    public void setTotalEosbAccrual(BigDecimal totalEosbAccrual) { this.totalEosbAccrual = totalEosbAccrual; }
}
