package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "gl_budget_versions", indexes = {
        @Index(name = "ix_gl_bv_ledger_name", columnList = "ledger_id, name", unique = true)
})
public class BudgetVersion extends AuditableEntity {
    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "fiscal_year", nullable = false)
    private int fiscalYear;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BudgetStatus status = BudgetStatus.Open;

    @Column(name = "is_current", nullable = false)
    @JsonProperty("isCurrent")
    private boolean isCurrent;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getFiscalYear() { return fiscalYear; }
    public void setFiscalYear(int fiscalYear) { this.fiscalYear = fiscalYear; }
    public BudgetStatus getStatus() { return status; }
    public void setStatus(BudgetStatus status) { this.status = status; }
    @JsonProperty("isCurrent")
    public boolean isCurrent() { return isCurrent; }
    public void setCurrent(boolean current) { isCurrent = current; }
}
