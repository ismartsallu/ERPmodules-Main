package com.erp.api.modules.gl;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "gl_recurring_journal_lines", indexes = {
        @Index(name = "ix_gl_rjlines_num", columnList = "recurring_journal_id, line_num", unique = true)
})
public class RecurringJournalLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recurring_journal_id", nullable = false)
    private long recurringJournalId;

    @Column(name = "line_num", nullable = false)
    private int lineNum;

    @Column(name = "code_combination_id", nullable = false)
    private long codeCombinationId;

    @Column(name = "entered_dr", nullable = false, precision = 18, scale = 2)
    private BigDecimal enteredDr = BigDecimal.ZERO;

    @Column(name = "entered_cr", nullable = false, precision = 18, scale = 2)
    private BigDecimal enteredCr = BigDecimal.ZERO;

    @Column(length = 250)
    private String description;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public long getRecurringJournalId() { return recurringJournalId; }
    public void setRecurringJournalId(long recurringJournalId) { this.recurringJournalId = recurringJournalId; }
    public int getLineNum() { return lineNum; }
    public void setLineNum(int lineNum) { this.lineNum = lineNum; }
    public long getCodeCombinationId() { return codeCombinationId; }
    public void setCodeCombinationId(long codeCombinationId) { this.codeCombinationId = codeCombinationId; }
    public BigDecimal getEnteredDr() { return enteredDr; }
    public void setEnteredDr(BigDecimal enteredDr) { this.enteredDr = enteredDr; }
    public BigDecimal getEnteredCr() { return enteredCr; }
    public void setEnteredCr(BigDecimal enteredCr) { this.enteredCr = enteredCr; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
