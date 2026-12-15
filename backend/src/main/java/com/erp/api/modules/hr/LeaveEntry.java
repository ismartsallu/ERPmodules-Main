package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "hr_leave_entries", indexes = {
        @Index(name = "ix_hr_leave_ent_emp_tp_dt", columnList = "employee_id, leave_type_id, entry_date")
})
public class LeaveEntry extends AuditableEntity {
    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(name = "leave_type_id", nullable = false)
    private long leaveTypeId;

    @Column(name = "entry_date", nullable = false)
    @JsonProperty("date")
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LeaveEntryKind kind = LeaveEntryKind.Opening;

    @Column(nullable = false, precision = 7, scale = 2)
    private BigDecimal days = BigDecimal.ZERO;

    @Column(name = "leave_request_id")
    private Long leaveRequestId;

    @Column(length = 100)
    private String reference;

    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public long getLeaveTypeId() { return leaveTypeId; }
    public void setLeaveTypeId(long leaveTypeId) { this.leaveTypeId = leaveTypeId; }
    @JsonProperty("date")
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public LeaveEntryKind getKind() { return kind; }
    public void setKind(LeaveEntryKind kind) { this.kind = kind; }
    public BigDecimal getDays() { return days; }
    public void setDays(BigDecimal days) { this.days = days; }
    public Long getLeaveRequestId() { return leaveRequestId; }
    public void setLeaveRequestId(Long leaveRequestId) { this.leaveRequestId = leaveRequestId; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
}
