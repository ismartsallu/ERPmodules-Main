package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "gl_encumbrance_entries", indexes = {
        @Index(name = "ix_gl_enc_doc", columnList = "document_type, document_id")
})
public class EncumbranceEntry extends AuditableEntity {
    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(name = "document_type", nullable = false, length = 30)
    private String documentType = "";

    @Column(name = "document_id", nullable = false)
    private long documentId;

    @Column(name = "line_ref", nullable = false, length = 50)
    private String lineRef = "";

    @Column(name = "code_combination_id", nullable = false)
    private long codeCombinationId;

    @Column(name = "period_id", nullable = false)
    private long periodId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, length = 20)
    private EncumbranceType entryType = EncumbranceType.Reserve;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }
    public long getDocumentId() { return documentId; }
    public void setDocumentId(long documentId) { this.documentId = documentId; }
    public String getLineRef() { return lineRef; }
    public void setLineRef(String lineRef) { this.lineRef = lineRef; }
    public long getCodeCombinationId() { return codeCombinationId; }
    public void setCodeCombinationId(long codeCombinationId) { this.codeCombinationId = codeCombinationId; }
    public long getPeriodId() { return periodId; }
    public void setPeriodId(long periodId) { this.periodId = periodId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public EncumbranceType getEntryType() { return entryType; }
    public void setEntryType(EncumbranceType entryType) { this.entryType = entryType; }
}
