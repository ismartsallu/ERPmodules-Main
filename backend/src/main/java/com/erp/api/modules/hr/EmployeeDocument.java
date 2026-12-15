package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "hr_employee_documents", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_emp_doc", columnNames = {"employee_id", "doc_type", "number"})
}, indexes = {
        @Index(name = "ix_hr_emp_doc_exp", columnList = "expiry_date")
})
public class EmployeeDocument extends AuditableEntity {
    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false, length = 20)
    private EmployeeDocType docType = EmployeeDocType.Other;

    @Column(nullable = false, length = 50)
    private String number = "";

    @Column(name = "issue_date")
    private LocalDate issueDate;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "issue_place", length = 100)
    private String issuePlace;

    @Column(name = "alert_days_before", nullable = false)
    private int alertDaysBefore = 60;

    @Column(name = "last_alerted_on")
    private LocalDate lastAlertedOn;

    @Column(name = "attachment_id")
    private Long attachmentId;

    @Column(length = 500)
    private String notes;

    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public EmployeeDocType getDocType() { return docType; }
    public void setDocType(EmployeeDocType docType) { this.docType = docType; }
    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public LocalDate getIssueDate() { return issueDate; }
    public void setIssueDate(LocalDate issueDate) { this.issueDate = issueDate; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }
    public String getIssuePlace() { return issuePlace; }
    public void setIssuePlace(String issuePlace) { this.issuePlace = issuePlace; }
    public int getAlertDaysBefore() { return alertDaysBefore; }
    public void setAlertDaysBefore(int alertDaysBefore) { this.alertDaysBefore = alertDaysBefore; }
    public LocalDate getLastAlertedOn() { return lastAlertedOn; }
    public void setLastAlertedOn(LocalDate lastAlertedOn) { this.lastAlertedOn = lastAlertedOn; }
    public Long getAttachmentId() { return attachmentId; }
    public void setAttachmentId(Long attachmentId) { this.attachmentId = attachmentId; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
