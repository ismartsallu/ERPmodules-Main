package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_locators", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_locators_sub_code", columnNames = {"sub_inventory_id", "code"})
})
public class Locator extends AuditableEntity {
    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(name = "sub_inventory_id", nullable = false)
    private long subInventoryId;

    @Column(nullable = false, length = 40)
    private String code = "";

    @Column(length = 150)
    private String description;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(long subInventoryId) { this.subInventoryId = subInventoryId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
