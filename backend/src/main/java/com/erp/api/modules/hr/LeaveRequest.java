package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "hr_leave_requests", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_leave_req_num", columnNames = "number")
}, indexes = {
        @Index(name = "ix_hr_leave_req_emp_dt", columnList = "employee_id, start_date")
})
public class LeaveRequest extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(name = "leave_type_id", nullable = false)
    private long leaveTypeId;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(nullable = false, precision = 7, scale = 2)
    private BigDecimal days = BigDecimal.ZERO;

    @Column(length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LeaveRequestStatus status = LeaveRequestStatus.Draft;

    @Column(name = "workflow_instance_id")
    private Long workflowInstanceId;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "pay_in_advance", nullable = false)
    private boolean payInAdvance;

    @Column(name = "advance_paid_run_id")
    private Long advancePaidRunId;

    @Column(name = "attachment_id")
    private Long attachmentId;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public long getLeaveTypeId() { return leaveTypeId; }
    public void setLeaveTypeId(long leaveTypeId) { this.leaveTypeId = leaveTypeId; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public BigDecimal getDays() { return days; }
    public void setDays(BigDecimal days) { this.days = days; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public LeaveRequestStatus getStatus() { return status; }
    public void setStatus(LeaveRequestStatus status) { this.status = status; }
    public Long getWorkflowInstanceId() { return workflowInstanceId; }
    public void setWorkflowInstanceId(Long workflowInstanceId) { this.workflowInstanceId = workflowInstanceId; }
    public Instant getDecidedAt() { return decidedAt; }
    public void setDecidedAt(Instant decidedAt) { this.decidedAt = decidedAt; }
    public boolean isPayInAdvance() { return payInAdvance; }
    public void setPayInAdvance(boolean payInAdvance) { this.payInAdvance = payInAdvance; }
    public Long getAdvancePaidRunId() { return advancePaidRunId; }
    public void setAdvancePaidRunId(Long advancePaidRunId) { this.advancePaidRunId = advancePaidRunId; }
    public Long getAttachmentId() { return attachmentId; }
    public void setAttachmentId(Long attachmentId) { this.attachmentId = attachmentId; }
}
