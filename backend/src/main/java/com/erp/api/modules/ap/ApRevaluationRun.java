package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ap_revaluation_runs", indexes = {
        @Index(name = "ix_ap_reval_ledger_period", columnList = "ledger_id, period_id")
})
public class ApRevaluationRun extends AuditableEntity {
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

    @Column(name = "invoice_count", nullable = false)
    private int invoiceCount;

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
    public int getInvoiceCount() { return invoiceCount; }
    public void setInvoiceCount(int invoiceCount) { this.invoiceCount = invoiceCount; }
    public Long getJournalId() { return journalId; }
    public void setJournalId(Long journalId) { this.journalId = journalId; }
}
