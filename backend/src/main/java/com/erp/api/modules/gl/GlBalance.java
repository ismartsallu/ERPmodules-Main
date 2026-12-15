package com.erp.api.modules.gl;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "gl_balances")
@IdClass(GlBalanceId.class)
public class GlBalance {
    @Id
    @Column(name = "ledger_id")
    private long ledgerId;

    @Id
    @Column(name = "code_combination_id")
    private long codeCombinationId;

    @Id
    @Column(name = "period_id")
    private long periodId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "balance_type", length = 20)
    private BalanceType balanceType = BalanceType.Actual;

    @Id
    @Column(name = "budget_version_id")
    private long budgetVersionId;

    @Column(name = "period_dr", nullable = false, precision = 18, scale = 2)
    private BigDecimal periodDr = BigDecimal.ZERO;

    @Column(name = "period_cr", nullable = false, precision = 18, scale = 2)
    private BigDecimal periodCr = BigDecimal.ZERO;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public long getCodeCombinationId() { return codeCombinationId; }
    public void setCodeCombinationId(long codeCombinationId) { this.codeCombinationId = codeCombinationId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public BalanceType getBalanceType() { return balanceType; }
    public void setBalanceType(BalanceType balanceType) { this.balanceType = balanceType; }
    public long getBudgetVersionId() { return budgetVersionId; }
    public void setBudgetVersionId(long budgetVersionId) { this.budgetVersionId = budgetVersionId; }
    public BigDecimal getPeriodDr() { return periodDr; }
    public void setPeriodDr(BigDecimal periodDr) { this.periodDr = periodDr; }
    public BigDecimal getPeriodCr() { return periodCr; }
    public void setPeriodCr(BigDecimal periodCr) { this.periodCr = periodCr; }
}
