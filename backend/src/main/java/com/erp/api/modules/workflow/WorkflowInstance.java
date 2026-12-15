package com.erp.api.modules.workflow;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "workflow_instances", indexes = {
        @Index(name = "ix_wf_inst_doc", columnList = "document_type, document_id")
})
public class WorkflowInstance extends AuditableEntity {
    @Column(name = "document_type", nullable = false, length = 30)
    private String documentType = "";

    @Column(name = "document_id", nullable = false)
    private long documentId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InstanceStatus status = InstanceStatus.Pending;

    @Column(name = "submitted_by", nullable = false)
    private long submittedBy;

    @Column(nullable = false)
    private boolean emergency;

    @Column(length = 500)
    private String reason;

    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }
    public long getDocumentId() { return documentId; }
    public void setDocumentId(long documentId) { this.documentId = documentId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public InstanceStatus getStatus() { return status; }
    public void setStatus(InstanceStatus status) { this.status = status; }
    public long getSubmittedBy() { return submittedBy; }
    public void setSubmittedBy(long submittedBy) { this.submittedBy = submittedBy; }
    public boolean isEmergency() { return emergency; }
    public void setEmergency(boolean emergency) { this.emergency = emergency; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
