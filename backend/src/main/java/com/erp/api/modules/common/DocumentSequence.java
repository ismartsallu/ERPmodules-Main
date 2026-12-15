package com.erp.api.modules.common;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "common_document_sequences", indexes = {
        @Index(name = "ix_common_seq_scope", columnList = "document_type, operating_unit_id, fiscal_year")
})
public class DocumentSequence extends AuditableEntity {
    @Column(name = "document_type", nullable = false, length = 30)
    private String documentType = "";

    @Column(name = "operating_unit_id")
    private Long operatingUnitId;

    @Column(name = "fiscal_year")
    private Integer fiscalYear;

    @Column(nullable = false, length = 10)
    private String prefix = "";

    @Column(name = "next_number", nullable = false)
    private long nextNumber = 1;

    @Column(nullable = false)
    private int padding = 6;

    @Column(name = "is_gapless", nullable = false)
    @JsonProperty("isGapless")
    private boolean isGapless = true;

    public String format(long number, int year) {
        String yearPart = fiscalYear == null ? "" : year + "-";
        String num = String.valueOf(number);
        String padded = num.length() >= padding ? num : "0".repeat(padding - num.length()) + num;
        return prefix + "-" + yearPart + padded;
    }

    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }
    public Long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(Long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public Integer getFiscalYear() { return fiscalYear; }
    public void setFiscalYear(Integer fiscalYear) { this.fiscalYear = fiscalYear; }
    public String getPrefix() { return prefix; }
    public void setPrefix(String prefix) { this.prefix = prefix; }
    public long getNextNumber() { return nextNumber; }
    public void setNextNumber(long nextNumber) { this.nextNumber = nextNumber; }
    public int getPadding() { return padding; }
    public void setPadding(int padding) { this.padding = padding; }
    @JsonProperty("isGapless")
    public boolean isGapless() { return isGapless; }
    public void setGapless(boolean gapless) { isGapless = gapless; }
}
