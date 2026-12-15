package com.erp.api.modules.inv;

import jakarta.persistence.*;

@Entity
@Table(name = "inv_org_parameters")
public class InventoryOrgParameter {
    @Id
    @Column(name = "org_id")
    private long orgId;

    @Column(name = "default_picking_rule_id")
    private Long defaultPickingRuleId;

    @Column(name = "lot_number_prefix", length = 20)
    private String lotNumberPrefix;

    @Column(name = "serial_number_prefix", length = 20)
    private String serialNumberPrefix;

    @Enumerated(EnumType.STRING)
    @Column(name = "lot_uniqueness", nullable = false, length = 20)
    private LotUniqueness lotUniqueness = LotUniqueness.None;

    @Column(name = "inventory_calendar_id")
    private Long inventoryCalendarId;

    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public Long getDefaultPickingRuleId() { return defaultPickingRuleId; }
    public void setDefaultPickingRuleId(Long defaultPickingRuleId) { this.defaultPickingRuleId = defaultPickingRuleId; }
    public String getLotNumberPrefix() { return lotNumberPrefix; }
    public void setLotNumberPrefix(String lotNumberPrefix) { this.lotNumberPrefix = lotNumberPrefix; }
    public String getSerialNumberPrefix() { return serialNumberPrefix; }
    public void setSerialNumberPrefix(String serialNumberPrefix) { this.serialNumberPrefix = serialNumberPrefix; }
    public LotUniqueness getLotUniqueness() { return lotUniqueness; }
    public void setLotUniqueness(LotUniqueness lotUniqueness) { this.lotUniqueness = lotUniqueness; }
    public Long getInventoryCalendarId() { return inventoryCalendarId; }
    public void setInventoryCalendarId(Long inventoryCalendarId) { this.inventoryCalendarId = inventoryCalendarId; }
}
