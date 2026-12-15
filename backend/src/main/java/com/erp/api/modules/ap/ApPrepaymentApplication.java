package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ap_prepayment_applications", indexes = {
        @Index(name = "ix_ap_prep_inv", columnList = "invoice_id"),
        @Index(name = "ix_ap_prep_pre", columnList = "prepayment_id")
})
public class ApPrepaymentApplication extends AuditableEntity {
    @Column(name = "prepayment_id", nullable = false)
    private long prepaymentId;

    @Column(name = "invoice_id", nullable = false)
    private long invoiceId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "gl_date", nullable = false)
    private LocalDate glDate;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    public long getPrepaymentId() { return prepaymentId; }
    public void setPrepaymentId(long prepaymentId) { this.prepaymentId = prepaymentId; }
    public long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(long invoiceId) { this.invoiceId = invoiceId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public LocalDate getGlDate() { return glDate; }
    public void setGlDate(LocalDate glDate) { this.glDate = glDate; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
}
