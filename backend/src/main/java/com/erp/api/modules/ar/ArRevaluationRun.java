package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ar_revaluation_runs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_reval_ledger_period", columnNames = {"ledger_id", "period_id"})
})
public class ArRevaluationRun extends AuditableEntity {
    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(name = "period_id", nullable = false)
    private long periodId;

    @Column(name = "rate_type", nullable = false, length = 20)
    private String rateType = "CORPORATE";

    @Column(name = "period_end_date", nullable = false)
    private LocalDate periodEndDate;

    @Column(name = "net_unrealised", nullable = false, precision = 18, scale = 2)
    private BigDecimal netUnrealised = BigDecimal.ZERO;

    @Column(name = "transaction_count", nullable = false)
    private int transactionCount;

    @Column(name = "journal_id")
    private Long journalId;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public String getRateType() { return rateType; }
    public void setRateType(String rateType) { this.rateType = rateType; }
    public LocalDate getPeriodEndDate() { return periodEndDate; }
    public void setPeriodEndDate(LocalDate periodEndDate) { this.periodEndDate = periodEndDate; }
    public BigDecimal getNetUnrealised() { return netUnrealised; }
    public void setNetUnrealised(BigDecimal netUnrealised) { this.netUnrealised = netUnrealised; }
    public int getTransactionCount() { return transactionCount; }
    public void setTransactionCount(int transactionCount) { this.transactionCount = transactionCount; }
    public Long getJournalId() { return journalId; }
    public void setJournalId(Long journalId) { this.journalId = journalId; }
}
