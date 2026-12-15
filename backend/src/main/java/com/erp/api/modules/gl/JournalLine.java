package com.erp.api.modules.gl;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "gl_journal_lines", indexes = {
        @Index(name = "ix_gl_jlines_num", columnList = "journal_id, line_num", unique = true)
})
public class JournalLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "journal_id", nullable = false)
    private long journalId;

    @Column(name = "line_num", nullable = false)
    private int lineNum;

    @Column(name = "code_combination_id", nullable = false)
    private long codeCombinationId;

    @Column(name = "entered_dr", nullable = false, precision = 18, scale = 2)
    private BigDecimal enteredDr = BigDecimal.ZERO;

    @Column(name = "entered_cr", nullable = false, precision = 18, scale = 2)
    private BigDecimal enteredCr = BigDecimal.ZERO;

    @Column(name = "accounted_dr", nullable = false, precision = 18, scale = 2)
    private BigDecimal accountedDr = BigDecimal.ZERO;

    @Column(name = "accounted_cr", nullable = false, precision = 18, scale = 2)
    private BigDecimal accountedCr = BigDecimal.ZERO;

    @Column(length = 250)
    private String description;

    @Column(length = 100)
    private String reference;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public long getJournalId() { return journalId; }
    public void setJournalId(long journalId) { this.journalId = journalId; }
    public int getLineNum() { return lineNum; }
    public void setLineNum(int lineNum) { this.lineNum = lineNum; }
    public long getCodeCombinationId() { return codeCombinationId; }
    public void setCodeCombinationId(long codeCombinationId) { this.codeCombinationId = codeCombinationId; }
    public BigDecimal getEnteredDr() { return enteredDr; }
    public void setEnteredDr(BigDecimal enteredDr) { this.enteredDr = enteredDr; }
    public BigDecimal getEnteredCr() { return enteredCr; }
    public void setEnteredCr(BigDecimal enteredCr) { this.enteredCr = enteredCr; }
    public BigDecimal getAccountedDr() { return accountedDr; }
    public void setAccountedDr(BigDecimal accountedDr) { this.accountedDr = accountedDr; }
    public BigDecimal getAccountedCr() { return accountedCr; }
    public void setAccountedCr(BigDecimal accountedCr) { this.accountedCr = accountedCr; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
}
