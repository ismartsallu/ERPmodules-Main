package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "gl_budget_transfers")
public class BudgetTransfer extends AuditableEntity {
    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(name = "budget_version_id", nullable = false)
    private long budgetVersionId;

    @Column(name = "from_code_combination_id", nullable = false)
    private long fromCodeCombinationId;

    @Column(name = "to_code_combination_id", nullable = false)
    private long toCodeCombinationId;

    @Column(name = "period_id", nullable = false)
    private long periodId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(nullable = false, length = 300)
    private String reason = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BudgetTransferStatus status = BudgetTransferStatus.Draft;

    @Column(length = 300)
    private String outcome;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public long getBudgetVersionId() { return budgetVersionId; }
    public void setBudgetVersionId(long budgetVersionId) { this.budgetVersionId = budgetVersionId; }
    public long getFromCodeCombinationId() { return fromCodeCombinationId; }
    public void setFromCodeCombinationId(long fromCodeCombinationId) { this.fromCodeCombinationId = fromCodeCombinationId; }
    public long getToCodeCombinationId() { return toCodeCombinationId; }
    public void setToCodeCombinationId(long toCodeCombinationId) { this.toCodeCombinationId = toCodeCombinationId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public BudgetTransferStatus getStatus() { return status; }
    public void setStatus(BudgetTransferStatus status) { this.status = status; }
    public String getOutcome() { return outcome; }
    public void setOutcome(String outcome) { this.outcome = outcome; }
}
