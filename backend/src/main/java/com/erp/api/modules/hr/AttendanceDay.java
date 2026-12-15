package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "hr_attendance_days", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_att_day_emp_dt", columnNames = {"employee_id", "work_date"})
})
public class AttendanceDay extends AuditableEntity {
    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(name = "shift_id")
    private Long shiftId;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_type", nullable = false, length = 10)
    private AttendanceDayType dayType = AttendanceDayType.Workday;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttendanceStatus status = AttendanceStatus.Absent;

    @Column(name = "first_in")
    private Instant firstIn;

    @Column(name = "last_out")
    private Instant lastOut;

    @Column(name = "worked_minutes", nullable = false)
    private int workedMinutes;

    @Column(name = "late_minutes", nullable = false)
    private int lateMinutes;

    @Column(name = "early_out_minutes", nullable = false)
    private int earlyOutMinutes;

    @Column(name = "overtime_minutes", nullable = false)
    private int overtimeMinutes;

    @Column(name = "shift_differential_minutes", nullable = false)
    private int shiftDifferentialMinutes;

    @Enumerated(EnumType.STRING)
    @Column(name = "overtime_approval", nullable = false, length = 10)
    private OvertimeApproval overtimeApproval = OvertimeApproval.None;

    @Column(name = "approved_overtime_minutes", nullable = false)
    private int approvedOvertimeMinutes;

    @Column(name = "leave_request_id")
    private Long leaveRequestId;

    @Column(name = "payroll_run_id")
    private Long payrollRunId;

    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public LocalDate getWorkDate() { return workDate; }
    public void setWorkDate(LocalDate workDate) { this.workDate = workDate; }
    public Long getShiftId() { return shiftId; }
    public void setShiftId(Long shiftId) { this.shiftId = shiftId; }
    public AttendanceDayType getDayType() { return dayType; }
    public void setDayType(AttendanceDayType dayType) { this.dayType = dayType; }
    public AttendanceStatus getStatus() { return status; }
    public void setStatus(AttendanceStatus status) { this.status = status; }
    public Instant getFirstIn() { return firstIn; }
    public void setFirstIn(Instant firstIn) { this.firstIn = firstIn; }
    public Instant getLastOut() { return lastOut; }
    public void setLastOut(Instant lastOut) { this.lastOut = lastOut; }
    public int getWorkedMinutes() { return workedMinutes; }
    public void setWorkedMinutes(int workedMinutes) { this.workedMinutes = workedMinutes; }
    public int getLateMinutes() { return lateMinutes; }
    public void setLateMinutes(int lateMinutes) { this.lateMinutes = lateMinutes; }
    public int getEarlyOutMinutes() { return earlyOutMinutes; }
    public void setEarlyOutMinutes(int earlyOutMinutes) { this.earlyOutMinutes = earlyOutMinutes; }
    public int getOvertimeMinutes() { return overtimeMinutes; }
    public void setOvertimeMinutes(int overtimeMinutes) { this.overtimeMinutes = overtimeMinutes; }
    public int getShiftDifferentialMinutes() { return shiftDifferentialMinutes; }
    public void setShiftDifferentialMinutes(int shiftDifferentialMinutes) { this.shiftDifferentialMinutes = shiftDifferentialMinutes; }
    public OvertimeApproval getOvertimeApproval() { return overtimeApproval; }
    public void setOvertimeApproval(OvertimeApproval overtimeApproval) { this.overtimeApproval = overtimeApproval; }
    public int getApprovedOvertimeMinutes() { return approvedOvertimeMinutes; }
    public void setApprovedOvertimeMinutes(int approvedOvertimeMinutes) { this.approvedOvertimeMinutes = approvedOvertimeMinutes; }
    public Long getLeaveRequestId() { return leaveRequestId; }
    public void setLeaveRequestId(Long leaveRequestId) { this.leaveRequestId = leaveRequestId; }
    public Long getPayrollRunId() { return payrollRunId; }
    public void setPayrollRunId(Long payrollRunId) { this.payrollRunId = payrollRunId; }
}
