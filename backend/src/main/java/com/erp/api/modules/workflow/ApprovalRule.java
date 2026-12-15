package com.erp.api.modules.workflow;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "workflow_approval_rules")
public class ApprovalRule extends AuditableEntity {
    @Column(name = "document_type", nullable = false, length = 30)
    private String documentType = "";

    @Column(name = "operating_unit_id")
    private Long operatingUnitId;

    @Column(name = "min_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal minAmount = BigDecimal.ZERO;

    @Column(name = "max_amount", precision = 18, scale = 2)
    private BigDecimal maxAmount;

    @Column(name = "approver_user_id", nullable = false)
    private long approverUserId;

    @Column(name = "seq_num", nullable = false)
    @JsonProperty("sequence")
    private int sequence;

    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }
    public Long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(Long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public BigDecimal getMinAmount() { return minAmount; }
    public void setMinAmount(BigDecimal minAmount) { this.minAmount = minAmount; }
    public BigDecimal getMaxAmount() { return maxAmount; }
    public void setMaxAmount(BigDecimal maxAmount) { this.maxAmount = maxAmount; }
    public long getApproverUserId() { return approverUserId; }
    public void setApproverUserId(long approverUserId) { this.approverUserId = approverUserId; }
    @JsonProperty("sequence")
    public int getSequence() { return sequence; }
    public void setSequence(int sequence) { this.sequence = sequence; }
}
