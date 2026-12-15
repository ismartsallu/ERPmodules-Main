package com.erp.api.modules.org;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Objects;

@Entity
@Table(name = "org_ledger_period_statuses")
@IdClass(LedgerPeriodStatus.Pk.class)
public class LedgerPeriodStatus {
    @Id
    @Column(name = "ledger_id")
    private Long ledgerId;

    @Id
    @Column(name = "period_id")
    private Long periodId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PeriodStatus status = PeriodStatus.NeverOpened;

    public Long getLedgerId() { return ledgerId; }
    public void setLedgerId(Long ledgerId) { this.ledgerId = ledgerId; }
    public Long getPeriodId() { return periodId; }
    public void setPeriodId(Long periodId) { this.periodId = periodId; }
    public PeriodStatus getStatus() { return status; }
    public void setStatus(PeriodStatus status) { this.status = status; }

    public static class Pk implements Serializable {
        private Long ledgerId;
        private Long periodId;
        public Pk() {}
        public Pk(Long ledgerId, Long periodId) { this.ledgerId = ledgerId; this.periodId = periodId; }
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Pk pk)) return false;
            return Objects.equals(ledgerId, pk.ledgerId) && Objects.equals(periodId, pk.periodId);
        }
        @Override public int hashCode() { return Objects.hash(ledgerId, periodId); }
    }
}
