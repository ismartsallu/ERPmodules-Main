package com.erp.api.modules.om;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "om_order_holds", indexes = {
        @Index(name = "ix_om_holds_order_status", columnList = "sales_order_id, status")
})
public class OrderHold extends AuditableEntity {
    @Column(name = "sales_order_id", nullable = false)
    private long salesOrderId;

    @Column(name = "line_id")
    private Long lineId;

    @Column(name = "hold_code", nullable = false, length = 30)
    private String holdCode = "";

    @Column(nullable = false, length = 500)
    private String reason = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderHoldStatus status = OrderHoldStatus.Open;

    @Column(name = "released_by")
    private Long releasedBy;

    @Column(name = "released_at")
    private Instant releasedAt;

    @Column(name = "release_reason", length = 500)
    private String releaseReason;

    public long getSalesOrderId() { return salesOrderId; }
    public void setSalesOrderId(long salesOrderId) { this.salesOrderId = salesOrderId; }
    public Long getLineId() { return lineId; }
    public void setLineId(Long lineId) { this.lineId = lineId; }
    public String getHoldCode() { return holdCode; }
    public void setHoldCode(String holdCode) { this.holdCode = holdCode; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public OrderHoldStatus getStatus() { return status; }
    public void setStatus(OrderHoldStatus status) { this.status = status; }
    public Long getReleasedBy() { return releasedBy; }
    public void setReleasedBy(Long releasedBy) { this.releasedBy = releasedBy; }
    public Instant getReleasedAt() { return releasedAt; }
    public void setReleasedAt(Instant releasedAt) { this.releasedAt = releasedAt; }
    public String getReleaseReason() { return releaseReason; }
    public void setReleaseReason(String releaseReason) { this.releaseReason = releaseReason; }
}
