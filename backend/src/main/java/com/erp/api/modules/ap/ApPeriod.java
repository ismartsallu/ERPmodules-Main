package com.erp.api.modules.ap;

import jakarta.persistence.*;

@Entity
@IdClass(ApPeriodId.class)
@Table(name = "ap_periods")
public class ApPeriod {
    @Id
    @Column(name = "ledger_id")
    private long ledgerId;

    @Id
    @Column(name = "period_id")
    private long periodId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApPeriodStatus status = ApPeriodStatus.Open;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public ApPeriodStatus getStatus() { return status; }
    public void setStatus(ApPeriodStatus status) { this.status = status; }
}
