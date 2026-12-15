package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "hr_attendance_punches", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_punch_emp_at", columnNames = {"employee_id", "punch_at"})
})
public class AttendancePunch extends AuditableEntity {
    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(name = "punch_at", nullable = false)
    private Instant punchAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PunchDirection direction = PunchDirection.In;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PunchSource source = PunchSource.Web;

    @Column(name = "device_id", length = 50)
    private String deviceId;

    @Column(name = "import_id")
    private Long importId;

    @Column(length = 200)
    private String note;

    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public Instant getPunchAt() { return punchAt; }
    public void setPunchAt(Instant punchAt) { this.punchAt = punchAt; }
    public PunchDirection getDirection() { return direction; }
    public void setDirection(PunchDirection direction) { this.direction = direction; }
    public PunchSource getSource() { return source; }
    public void setSource(PunchSource source) { this.source = source; }
    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
    public Long getImportId() { return importId; }
    public void setImportId(Long importId) { this.importId = importId; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
