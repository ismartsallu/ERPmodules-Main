package com.erp.api.modules.workflow;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "workflow_approval_limits", indexes = {
        @Index(name = "ix_wf_limits_doc_title", columnList = "document_type, job_title", unique = true)
})
public class ApprovalLimit extends AuditableEntity {
    @Column(name = "document_type", nullable = false, length = 30)
    private String documentType = "";

    @Column(name = "job_title", nullable = false, length = 100)
    private String jobTitle = "";

    @Column(name = "min_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal minAmount = BigDecimal.ZERO;

    @Column(name = "max_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal maxAmount = BigDecimal.ZERO;

    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }
    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }
    public BigDecimal getMinAmount() { return minAmount; }
    public void setMinAmount(BigDecimal minAmount) { this.minAmount = minAmount; }
    public BigDecimal getMaxAmount() { return maxAmount; }
    public void setMaxAmount(BigDecimal maxAmount) { this.maxAmount = maxAmount; }
}
