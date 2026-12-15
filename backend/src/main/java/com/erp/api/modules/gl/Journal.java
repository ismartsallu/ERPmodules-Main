package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "gl_journals", indexes = {
        @Index(name = "ix_gl_journals_number", columnList = "number", unique = true),
        @Index(name = "ix_gl_journals_ledger_period_status", columnList = "ledger_id, period_id, status"),
        @Index(name = "ix_gl_journals_source", columnList = "source_module, source_reference")
})
public class Journal extends AuditableEntity {
    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(nullable = false, length = 50, unique = true)
    private String number = "";

    @Column(nullable = false, length = 150)
    private String name = "";

    @Column(length = 500)
    private String description;

    @Column(name = "source_code", nullable = false, length = 30)
    private String sourceCode = JournalSources.MANUAL;

    @Column(name = "category_code", length = 30)
    private String categoryCode;

    @Column(name = "period_id", nullable = false)
    private long periodId;

    @Column(name = "accounting_date", nullable = false)
    private LocalDate accountingDate;

    @Column(nullable = false, length = 3)
    private String currency = "";

    @Column(name = "rate_type", length = 20)
    private String rateType;

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private JournalStatus status = JournalStatus.Draft;

    @Column(name = "reversed_journal_id")
    private Long reversedJournalId;

    @Column(name = "reversal_of_id")
    private Long reversalOfId;

    @Column(name = "auto_reverse", nullable = false)
    private boolean autoReverse;

    @Column(name = "posted_at")
    private Instant postedAt;

    @Column(name = "posted_by")
    private Long postedBy;

    @Column(name = "source_module", length = 30)
    private String sourceModule;

    @Column(name = "source_reference", length = 100)
    private String sourceReference;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }
    public String getCategoryCode() { return categoryCode; }
    public void setCategoryCode(String categoryCode) { this.categoryCode = categoryCode; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public LocalDate getAccountingDate() { return accountingDate; }
    public void setAccountingDate(LocalDate accountingDate) { this.accountingDate = accountingDate; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getRateType() { return rateType; }
    public void setRateType(String rateType) { this.rateType = rateType; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public JournalStatus getStatus() { return status; }
    public void setStatus(JournalStatus status) { this.status = status; }
    public Long getReversedJournalId() { return reversedJournalId; }
    public void setReversedJournalId(Long reversedJournalId) { this.reversedJournalId = reversedJournalId; }
    public Long getReversalOfId() { return reversalOfId; }
    public void setReversalOfId(Long reversalOfId) { this.reversalOfId = reversalOfId; }
    public boolean isAutoReverse() { return autoReverse; }
    public void setAutoReverse(boolean autoReverse) { this.autoReverse = autoReverse; }
    public Instant getPostedAt() { return postedAt; }
    public void setPostedAt(Instant postedAt) { this.postedAt = postedAt; }
    public Long getPostedBy() { return postedBy; }
    public void setPostedBy(Long postedBy) { this.postedBy = postedBy; }
    public String getSourceModule() { return sourceModule; }
    public void setSourceModule(String sourceModule) { this.sourceModule = sourceModule; }
    public String getSourceReference() { return sourceReference; }
    public void setSourceReference(String sourceReference) { this.sourceReference = sourceReference; }
}
