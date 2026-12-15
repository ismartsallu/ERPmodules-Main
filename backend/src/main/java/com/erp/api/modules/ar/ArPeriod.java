package com.erp.api.modules.ar;

import jakarta.persistence.*;

@Entity
@IdClass(ArPeriodId.class)
@Table(name = "ar_periods")
public class ArPeriod {
    @Id
    @Column(name = "ledger_id")
    private long ledgerId;

    @Id
    @Column(name = "period_id")
    private long periodId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArPeriodStatus status = ArPeriodStatus.Open;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public ArPeriodStatus getStatus() { return status; }
    public void setStatus(ArPeriodStatus status) { this.status = status; }
}
