package com.erp.api.modules.gl;

import java.io.Serializable;
import java.util.Objects;

public class GlBalanceId implements Serializable {
    private long ledgerId;
    private long codeCombinationId;
    private long periodId;
    private BalanceType balanceType;
    private long budgetVersionId;

    public GlBalanceId() {}

    public GlBalanceId(long ledgerId, long codeCombinationId, long periodId, BalanceType balanceType, long budgetVersionId) {
        this.ledgerId = ledgerId;
        this.codeCombinationId = codeCombinationId;
        this.periodId = periodId;
        this.balanceType = balanceType;
        this.budgetVersionId = budgetVersionId;
    }

    public long getLedgerId() { return ledgerId; }
    public long getCodeCombinationId() { return codeCombinationId; }
    public long getPeriodId() { return periodId; }
    public BalanceType getBalanceType() { return balanceType; }
    public long getBudgetVersionId() { return budgetVersionId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GlBalanceId that)) return false;
        return ledgerId == that.ledgerId
                && codeCombinationId == that.codeCombinationId
                && periodId == that.periodId
                && budgetVersionId == that.budgetVersionId
                && balanceType == that.balanceType;
    }

    @Override
    public int hashCode() {
        return Objects.hash(ledgerId, codeCombinationId, periodId, balanceType, budgetVersionId);
    }
}
