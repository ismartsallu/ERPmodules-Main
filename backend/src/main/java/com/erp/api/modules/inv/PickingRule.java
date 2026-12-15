package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_picking_rules", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_picking_rules_code", columnNames = "code")
})
public class PickingRule extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PickingMethod method = PickingMethod.Fifo;

    @Enumerated(EnumType.STRING)
    @Column(name = "locator_order", nullable = false, length = 10)
    private LocatorSortOrder locatorOrder = LocatorSortOrder.Asc;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public PickingMethod getMethod() { return method; }
    public void setMethod(PickingMethod method) { this.method = method; }
    public LocatorSortOrder getLocatorOrder() { return locatorOrder; }
    public void setLocatorOrder(LocatorSortOrder locatorOrder) { this.locatorOrder = locatorOrder; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
