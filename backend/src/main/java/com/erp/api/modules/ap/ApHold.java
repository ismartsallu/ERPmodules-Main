package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "ap_holds", indexes = {
        @Index(name = "ix_ap_holds_inv_status", columnList = "invoice_id, status")
})
public class ApHold extends AuditableEntity {
    @Column(name = "invoice_id", nullable = false)
    private long invoiceId;

    @Column(name = "line_id")
    private Long lineId;

    @Column(name = "hold_code", nullable = false, length = 40)
    private String holdCode = "";

    @Column(nullable = false, length = 400)
    private String reason = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HoldStatus status = HoldStatus.Open;

    @Column(name = "released_by")
    private Long releasedBy;

    @Column(name = "released_at")
    private Instant releasedAt;

    @Column(name = "release_reason", length = 400)
    private String releaseReason;

    public long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(long invoiceId) { this.invoiceId = invoiceId; }
    public Long getLineId() { return lineId; }
    public void setLineId(Long lineId) { this.lineId = lineId; }
    public String getHoldCode() { return holdCode; }
    public void setHoldCode(String holdCode) { this.holdCode = holdCode; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public HoldStatus getStatus() { return status; }
    public void setStatus(HoldStatus status) { this.status = status; }
    public Long getReleasedBy() { return releasedBy; }
    public void setReleasedBy(Long releasedBy) { this.releasedBy = releasedBy; }
    public Instant getReleasedAt() { return releasedAt; }
    public void setReleasedAt(Instant releasedAt) { this.releasedAt = releasedAt; }
    public String getReleaseReason() { return releaseReason; }
    public void setReleaseReason(String releaseReason) { this.releaseReason = releaseReason; }
}
