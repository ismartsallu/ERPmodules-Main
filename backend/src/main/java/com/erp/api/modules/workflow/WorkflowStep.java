package com.erp.api.modules.workflow;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "workflow_steps", indexes = {
        @Index(name = "ix_wf_step_inst_seq", columnList = "instance_id, seq", unique = true),
        @Index(name = "ix_wf_step_approver_status", columnList = "approver_user_id, status")
})
public class WorkflowStep extends AuditableEntity {
    @Column(name = "instance_id", nullable = false)
    private long instanceId;

    @Column(nullable = false)
    private int seq;

    @Column(name = "approver_user_id", nullable = false)
    private long approverUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StepStatus status = StepStatus.Pending;

    @Column(name = "acted_by")
    private Long actedBy;

    @Column(name = "acted_at")
    private Instant actedAt;

    @Column(name = "comment_text", length = 1000)
    private String comment;

    @Column(name = "delegated_from")
    private Long delegatedFrom;

    public long getInstanceId() { return instanceId; }
    public void setInstanceId(long instanceId) { this.instanceId = instanceId; }
    public int getSeq() { return seq; }
    public void setSeq(int seq) { this.seq = seq; }
    public long getApproverUserId() { return approverUserId; }
    public void setApproverUserId(long approverUserId) { this.approverUserId = approverUserId; }
    public StepStatus getStatus() { return status; }
    public void setStatus(StepStatus status) { this.status = status; }
    public Long getActedBy() { return actedBy; }
    public void setActedBy(Long actedBy) { this.actedBy = actedBy; }
    public Instant getActedAt() { return actedAt; }
    public void setActedAt(Instant actedAt) { this.actedAt = actedAt; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public Long getDelegatedFrom() { return delegatedFrom; }
    public void setDelegatedFrom(Long delegatedFrom) { this.delegatedFrom = delegatedFrom; }
}
