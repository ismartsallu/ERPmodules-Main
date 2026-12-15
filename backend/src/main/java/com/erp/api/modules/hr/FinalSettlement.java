package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "hr_final_settlements", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_final_settle_num", columnNames = "number")
}, indexes = {
        @Index(name = "ix_hr_final_settle_emp", columnList = "employee_id")
})
public class FinalSettlement extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(name = "termination_date", nullable = false)
    private LocalDate terminationDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TerminationReason reason = TerminationReason.Resignation;

    @Column(name = "service_years", nullable = false, precision = 9, scale = 4)
    private BigDecimal serviceYears = BigDecimal.ZERO;

    @Column(name = "last_monthly_wage", nullable = false, precision = 18, scale = 2)
    private BigDecimal lastMonthlyWage = BigDecimal.ZERO;

    @Column(name = "eosb_full_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal eosbFullAmount = BigDecimal.ZERO;

    @Column(name = "eosb_factor", nullable = false, precision = 9, scale = 6)
    private BigDecimal eosbFactor = BigDecimal.ZERO;

    @Column(name = "eosb_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal eosbAmount = BigDecimal.ZERO;

    @Column(name = "leave_days", nullable = false, precision = 7, scale = 2)
    private BigDecimal leaveDays = BigDecimal.ZERO;

    @Column(name = "leave_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal leaveAmount = BigDecimal.ZERO;

    @Column(name = "other_earnings", nullable = false, precision = 18, scale = 2)
    private BigDecimal otherEarnings = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal deductions = BigDecimal.ZERO;

    @Column(name = "net_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal netAmount = BigDecimal.ZERO;

    @Column(length = 500)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SettlementStatus status = SettlementStatus.Draft;

    @Column(name = "workflow_instance_id")
    private Long workflowInstanceId;

    @Column(name = "journal_id")
    private Long journalId;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public LocalDate getTerminationDate() { return terminationDate; }
    public void setTerminationDate(LocalDate terminationDate) { this.terminationDate = terminationDate; }
    public TerminationReason getReason() { return reason; }
    public void setReason(TerminationReason reason) { this.reason = reason; }
    public BigDecimal getServiceYears() { return serviceYears; }
    public void setServiceYears(BigDecimal serviceYears) { this.serviceYears = serviceYears; }
    public BigDecimal getLastMonthlyWage() { return lastMonthlyWage; }
    public void setLastMonthlyWage(BigDecimal lastMonthlyWage) { this.lastMonthlyWage = lastMonthlyWage; }
    public BigDecimal getEosbFullAmount() { return eosbFullAmount; }
    public void setEosbFullAmount(BigDecimal eosbFullAmount) { this.eosbFullAmount = eosbFullAmount; }
    public BigDecimal getEosbFactor() { return eosbFactor; }
    public void setEosbFactor(BigDecimal eosbFactor) { this.eosbFactor = eosbFactor; }
    public BigDecimal getEosbAmount() { return eosbAmount; }
    public void setEosbAmount(BigDecimal eosbAmount) { this.eosbAmount = eosbAmount; }
    public BigDecimal getLeaveDays() { return leaveDays; }
    public void setLeaveDays(BigDecimal leaveDays) { this.leaveDays = leaveDays; }
    public BigDecimal getLeaveAmount() { return leaveAmount; }
    public void setLeaveAmount(BigDecimal leaveAmount) { this.leaveAmount = leaveAmount; }
    public BigDecimal getOtherEarnings() { return otherEarnings; }
    public void setOtherEarnings(BigDecimal otherEarnings) { this.otherEarnings = otherEarnings; }
    public BigDecimal getDeductions() { return deductions; }
    public void setDeductions(BigDecimal deductions) { this.deductions = deductions; }
    public BigDecimal getNetAmount() { return netAmount; }
    public void setNetAmount(BigDecimal netAmount) { this.netAmount = netAmount; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public SettlementStatus getStatus() { return status; }
    public void setStatus(SettlementStatus status) { this.status = status; }
    public Long getWorkflowInstanceId() { return workflowInstanceId; }
    public void setWorkflowInstanceId(Long workflowInstanceId) { this.workflowInstanceId = workflowInstanceId; }
    public Long getJournalId() { return journalId; }
    public void setJournalId(Long journalId) { this.journalId = journalId; }
    public LocalDate getPaidOn() { return paidOn; }
    public void setPaidOn(LocalDate paidOn) { this.paidOn = paidOn; }
}
