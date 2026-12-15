package com.erp.api.modules.ap;

import java.io.Serializable;
import java.util.Objects;

public class ApPeriodId implements Serializable {
    private long ledgerId;
    private long periodId;

    public ApPeriodId() {}
    public ApPeriodId(long ledgerId, long periodId) {
        this.ledgerId = ledgerId;
        this.periodId = periodId;
    }

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ApPeriodId that)) return false;
        return ledgerId == that.ledgerId && periodId == that.periodId;
    }

    @Override
    public int hashCode() {
        return Objects.hash(ledgerId, periodId);
    }
}
