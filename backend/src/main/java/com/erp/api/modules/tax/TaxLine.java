package com.erp.api.modules.tax;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "tax_lines", indexes = {
        @Index(name = "ix_tax_lines_doc", columnList = "source_module, document_type, document_id"),
        @Index(name = "ix_tax_lines_date", columnList = "tax_date")
})
public class TaxLine extends AuditableEntity {
    @Column(name = "source_module", nullable = false, length = 10)
    private String sourceModule = "";

    @Column(name = "document_type", nullable = false, length = 30)
    private String documentType = "";

    @Column(name = "document_id", nullable = false)
    private long documentId;

    @Column(name = "line_ref", length = 30)
    private String lineRef;

    @Column(name = "tax_code_id", nullable = false)
    private long taxCodeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TaxDirection direction = TaxDirection.Input;

    @Column(name = "tax_date", nullable = false)
    private LocalDate taxDate;

    @Column(name = "taxable_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxableAmount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "recoverable_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal recoverableAmount = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency = "";

    @Column(name = "party_name", length = 150)
    private String partyName;

    @Column(name = "party_vat_number", length = 30)
    private String partyVatNumber;

    public String getSourceModule() { return sourceModule; }
    public void setSourceModule(String sourceModule) { this.sourceModule = sourceModule; }
    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }
    public long getDocumentId() { return documentId; }
    public void setDocumentId(long documentId) { this.documentId = documentId; }
    public String getLineRef() { return lineRef; }
    public void setLineRef(String lineRef) { this.lineRef = lineRef; }
    public long getTaxCodeId() { return taxCodeId; }
    public void setTaxCodeId(long taxCodeId) { this.taxCodeId = taxCodeId; }
    public TaxDirection getDirection() { return direction; }
    public void setDirection(TaxDirection direction) { this.direction = direction; }
    public LocalDate getTaxDate() { return taxDate; }
    public void setTaxDate(LocalDate taxDate) { this.taxDate = taxDate; }
    public BigDecimal getTaxableAmount() { return taxableAmount; }
    public void setTaxableAmount(BigDecimal taxableAmount) { this.taxableAmount = taxableAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal taxAmount) { this.taxAmount = taxAmount; }
    public BigDecimal getRecoverableAmount() { return recoverableAmount; }
    public void setRecoverableAmount(BigDecimal recoverableAmount) { this.recoverableAmount = recoverableAmount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getPartyName() { return partyName; }
    public void setPartyName(String partyName) { this.partyName = partyName; }
    public String getPartyVatNumber() { return partyVatNumber; }
    public void setPartyVatNumber(String partyVatNumber) { this.partyVatNumber = partyVatNumber; }
}
