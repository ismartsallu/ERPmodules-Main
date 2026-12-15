package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "hr_checklist_template_tasks", indexes = {
        @Index(name = "ix_hr_chk_tpl_tasks_tpl", columnList = "template_id, seq")
})
public class ChecklistTemplateTask extends AuditableEntity {
    @Column(name = "template_id", nullable = false)
    private long templateId;

    @Column(nullable = false)
    private int seq;

    @Column(nullable = false, length = 200)
    private String title = "";

    @Column(name = "assignee_user_id")
    private Long assigneeUserId;

    @Column(name = "due_offset_days", nullable = false)
    private int dueOffsetDays;

    @Column(name = "requires_acknowledgement", nullable = false)
    private boolean requiresAcknowledgement;

    public long getTemplateId() { return templateId; }
    public void setTemplateId(long templateId) { this.templateId = templateId; }
    public int getSeq() { return seq; }
    public void setSeq(int seq) { this.seq = seq; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Long getAssigneeUserId() { return assigneeUserId; }
    public void setAssigneeUserId(Long assigneeUserId) { this.assigneeUserId = assigneeUserId; }
    public int getDueOffsetDays() { return dueOffsetDays; }
    public void setDueOffsetDays(int dueOffsetDays) { this.dueOffsetDays = dueOffsetDays; }
    public boolean isRequiresAcknowledgement() { return requiresAcknowledgement; }
    public void setRequiresAcknowledgement(boolean requiresAcknowledgement) { this.requiresAcknowledgement = requiresAcknowledgement; }
}
