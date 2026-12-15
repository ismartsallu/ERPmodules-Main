package com.erp.api.modules.org;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "org_ledgers", indexes = {
        @Index(name = "ix_org_ledgers_name", columnList = "name", unique = true)
})
public class Ledger extends AuditableEntity {
    @Column(nullable = false, length = 100, unique = true)
    private String name = "";

    @Column(name = "legal_entity_id", nullable = false)
    private Long legalEntityId;

    @Column(nullable = false, length = 3)
    private String currency = "";

    @Column(name = "calendar_id", nullable = false)
    private Long calendarId;

    @Column(name = "coa_id")
    private Long coaId;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Long getLegalEntityId() { return legalEntityId; }
    public void setLegalEntityId(Long legalEntityId) { this.legalEntityId = legalEntityId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public Long getCalendarId() { return calendarId; }
    public void setCalendarId(Long calendarId) { this.calendarId = calendarId; }
    public Long getCoaId() { return coaId; }
    public void setCoaId(Long coaId) { this.coaId = coaId; }
}
