package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "gl_budget_entries", indexes = {
        @Index(name = "ix_gl_be_ver_cc_per", columnList = "version_id, code_combination_id, period_id")
})
public class BudgetEntry extends AuditableEntity {
    @Column(name = "version_id", nullable = false)
    private long versionId;

    @Column(name = "code_combination_id", nullable = false)
    private long codeCombinationId;

    @Column(name = "period_id", nullable = false)
    private long periodId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(length = 200)
    private String note;

    public long getVersionId() { return versionId; }
    public void setVersionId(long versionId) { this.versionId = versionId; }
    public long getCodeCombinationId() { return codeCombinationId; }
    public void setCodeCombinationId(long codeCombinationId) { this.codeCombinationId = codeCombinationId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
