package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "hr_employee_assets", indexes = {
        @Index(name = "ix_hr_emp_assets_emp", columnList = "employee_id")
})
public class EmployeeAsset extends AuditableEntity {
    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(nullable = false, length = 200)
    private String description = "";

    @Column(name = "serial_number", length = 100)
    private String serialNumber;

    @Column(name = "assigned_on", nullable = false)
    private LocalDate assignedOn;

    @Column(name = "returned_on")
    private LocalDate returnedOn;

    @Column(name = "asset_condition", length = 200)
    @JsonProperty("condition")
    private String condition;

    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }
    public LocalDate getAssignedOn() { return assignedOn; }
    public void setAssignedOn(LocalDate assignedOn) { this.assignedOn = assignedOn; }
    public LocalDate getReturnedOn() { return returnedOn; }
    public void setReturnedOn(LocalDate returnedOn) { this.returnedOn = returnedOn; }
    @JsonProperty("condition")
    public String getCondition() { return condition; }
    public void setCondition(String condition) { this.condition = condition; }
}
