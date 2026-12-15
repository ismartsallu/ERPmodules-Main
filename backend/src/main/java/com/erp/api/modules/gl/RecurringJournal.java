package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "gl_recurring_journals", indexes = {
        @Index(name = "ix_gl_rjr_ledger_name", columnList = "ledger_id, name", unique = true)
})
public class RecurringJournal extends AuditableEntity {
    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(nullable = false, length = 150)
    private String name = "";

    @Column(length = 500)
    private String description;

    @Column(name = "category_code", length = 30)
    private String categoryCode;

    @Column(nullable = false, length = 3)
    private String currency = "";

    @Column(nullable = false, length = 20)
    private String schedule = "Monthly";

    @Column(name = "auto_reverse", nullable = false)
    private boolean autoReverse;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    @Column(name = "last_generated_period_id")
    private Long lastGeneratedPeriodId;

    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCategoryCode() { return categoryCode; }
    public void setCategoryCode(String categoryCode) { this.categoryCode = categoryCode; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getSchedule() { return schedule; }
    public void setSchedule(String schedule) { this.schedule = schedule; }
    public boolean isAutoReverse() { return autoReverse; }
    public void setAutoReverse(boolean autoReverse) { this.autoReverse = autoReverse; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public Long getLastGeneratedPeriodId() { return lastGeneratedPeriodId; }
    public void setLastGeneratedPeriodId(Long lastGeneratedPeriodId) { this.lastGeneratedPeriodId = lastGeneratedPeriodId; }
}
