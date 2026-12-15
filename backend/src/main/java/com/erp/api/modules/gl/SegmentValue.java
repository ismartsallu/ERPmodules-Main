package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "gl_segment_values", indexes = {
        @Index(name = "ix_gl_seg_val", columnList = "segment_id, val_code", unique = true)
})
public class SegmentValue extends AuditableEntity {
    @Column(name = "segment_id", nullable = false)
    private long segmentId;

    @Column(name = "val_code", nullable = false, length = 30)
    @JsonProperty("value")
    private String value = "";

    @Column(nullable = false, length = 150)
    private String description = "";

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "is_summary", nullable = false)
    @JsonProperty("isSummary")
    private boolean isSummary;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", length = 20)
    private AccountType accountType;

    @Column(name = "allow_budgeting", nullable = false)
    private boolean allowBudgeting = true;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getSegmentId() { return segmentId; }
    public void setSegmentId(long segmentId) { this.segmentId = segmentId; }
    @JsonProperty("value")
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    @JsonProperty("isSummary")
    public boolean isSummary() { return isSummary; }
    public void setSummary(boolean summary) { isSummary = summary; }
    public AccountType getAccountType() { return accountType; }
    public void setAccountType(AccountType accountType) { this.accountType = accountType; }
    public boolean isAllowBudgeting() { return allowBudgeting; }
    public void setAllowBudgeting(boolean allowBudgeting) { this.allowBudgeting = allowBudgeting; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
