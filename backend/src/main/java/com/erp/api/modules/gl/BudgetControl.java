package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "gl_budget_controls")
public class BudgetControl extends AuditableEntity {
    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(name = "budget_version_id", nullable = false)
    private long budgetVersionId;

    @Column(name = "code_prefix", length = 200)
    private String codePrefix;

    @Column(name = "code_combination_id")
    private Long codeCombinationId;

    @Column(name = "cost_center_value", length = 30)
    private String costCenterValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "control_type", nullable = false, length = 20)
    private BudgetControlType controlType = BudgetControlType.Absolute;

    @Enumerated(EnumType.STRING)
    @Column(name = "time_basis", nullable = false, length = 20)
    private BudgetTimeBasis timeBasis = BudgetTimeBasis.Period;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public long getBudgetVersionId() { return budgetVersionId; }
    public void setBudgetVersionId(long budgetVersionId) { this.budgetVersionId = budgetVersionId; }
    public String getCodePrefix() { return codePrefix; }
    public void setCodePrefix(String codePrefix) { this.codePrefix = codePrefix; }
    public Long getCodeCombinationId() { return codeCombinationId; }
    public void setCodeCombinationId(Long codeCombinationId) { this.codeCombinationId = codeCombinationId; }
    public String getCostCenterValue() { return costCenterValue; }
    public void setCostCenterValue(String costCenterValue) { this.costCenterValue = costCenterValue; }
    public BudgetControlType getControlType() { return controlType; }
    public void setControlType(BudgetControlType controlType) { this.controlType = controlType; }
    public BudgetTimeBasis getTimeBasis() { return timeBasis; }
    public void setTimeBasis(BudgetTimeBasis timeBasis) { this.timeBasis = timeBasis; }
}
