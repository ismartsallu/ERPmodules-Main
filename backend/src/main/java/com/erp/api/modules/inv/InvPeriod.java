package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "inv_periods", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_periods_org_period", columnNames = {"org_id", "period_id"})
})
public class InvPeriod extends AuditableEntity {
    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(name = "period_id", nullable = false)
    private long periodId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InvPeriodStatus status = InvPeriodStatus.Open;

    @Column(name = "closed_at")
    private Instant closedAt;

    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public InvPeriodStatus getStatus() { return status; }
    public void setStatus(InvPeriodStatus status) { this.status = status; }
    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
}
