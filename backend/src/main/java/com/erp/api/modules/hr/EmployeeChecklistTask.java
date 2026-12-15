package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "hr_employee_checklist_tasks", indexes = {
        @Index(name = "ix_hr_emp_chk_tasks_cl", columnList = "checklist_id, seq")
})
public class EmployeeChecklistTask extends AuditableEntity {
    @Column(name = "checklist_id", nullable = false)
    private long checklistId;

    @Column(nullable = false)
    private int seq;

    @Column(nullable = false, length = 200)
    private String title = "";

    @Column(name = "assignee_user_id")
    private Long assigneeUserId;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "requires_acknowledgement", nullable = false)
    private boolean requiresAcknowledgement;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ChecklistTaskStatus status = ChecklistTaskStatus.Pending;

    @Column(name = "completed_by_user_id")
    private Long completedByUserId;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(length = 500)
    private String notes;

    public long getChecklistId() { return checklistId; }
    public void setChecklistId(long checklistId) { this.checklistId = checklistId; }
    public int getSeq() { return seq; }
    public void setSeq(int seq) { this.seq = seq; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Long getAssigneeUserId() { return assigneeUserId; }
    public void setAssigneeUserId(Long assigneeUserId) { this.assigneeUserId = assigneeUserId; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public boolean isRequiresAcknowledgement() { return requiresAcknowledgement; }
    public void setRequiresAcknowledgement(boolean requiresAcknowledgement) { this.requiresAcknowledgement = requiresAcknowledgement; }
    public ChecklistTaskStatus getStatus() { return status; }
    public void setStatus(ChecklistTaskStatus status) { this.status = status; }
    public Long getCompletedByUserId() { return completedByUserId; }
    public void setCompletedByUserId(Long completedByUserId) { this.completedByUserId = completedByUserId; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
