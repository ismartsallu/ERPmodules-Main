package com.erp.api.modules.org;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "org_fiscal_calendars", indexes = {
        @Index(name = "ix_org_fiscal_calendars_name", columnList = "name", unique = true)
})
public class FiscalCalendar extends AuditableEntity {
    @Column(nullable = false, length = 50, unique = true)
    private String name = "";

    @Column(name = "start_month", nullable = false)
    private int startMonth = 1;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getStartMonth() { return startMonth; }
    public void setStartMonth(int startMonth) { this.startMonth = startMonth; }
}
