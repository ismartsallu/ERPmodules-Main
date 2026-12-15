package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "ar_dunning_letters", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_dun_ltr_run_cust", columnNames = {"run_id", "customer_id"})
}, indexes = {
        @Index(name = "ix_ar_dun_ltr_cust_sent", columnList = "customer_id, sent_at")
})
public class DunningLetter extends AuditableEntity {
    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(name = "customer_id", nullable = false)
    private long customerId;

    @Column(name = "level_id", nullable = false)
    private long levelId;

    @Column(name = "overdue_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal overdueAmount = BigDecimal.ZERO;

    @Column(length = 200)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DunningLetterStatus status = DunningLetterStatus.Pending;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "skip_reason", length = 300)
    private String skipReason;

    public long getRunId() { return runId; }
    public void setRunId(long runId) { this.runId = runId; }
    public long getCustomerId() { return customerId; }
    public void setCustomerId(long customerId) { this.customerId = customerId; }
    public long getLevelId() { return levelId; }
    public void setLevelId(long levelId) { this.levelId = levelId; }
    public BigDecimal getOverdueAmount() { return overdueAmount; }
    public void setOverdueAmount(BigDecimal overdueAmount) { this.overdueAmount = overdueAmount; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public DunningLetterStatus getStatus() { return status; }
    public void setStatus(DunningLetterStatus status) { this.status = status; }
    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
    public String getSkipReason() { return skipReason; }
    public void setSkipReason(String skipReason) { this.skipReason = skipReason; }
}
