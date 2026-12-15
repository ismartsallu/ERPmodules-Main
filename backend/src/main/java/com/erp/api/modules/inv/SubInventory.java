package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_sub_inventories", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_sub_inventories_org_code", columnNames = {"org_id", "code"})
})
public class SubInventory extends AuditableEntity {
    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(nullable = false, length = 10)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubInventoryType type = SubInventoryType.Storage;

    @Column(name = "is_temporary", nullable = false)
    @JsonProperty("isTemporary")
    private boolean isTemporary;

    @Column(name = "quantity_tracked", nullable = false)
    private boolean quantityTracked = true;

    @Column(name = "asset_inventory", nullable = false)
    private boolean assetInventory = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "locator_control", nullable = false, length = 20)
    private LocatorControl locatorControl = LocatorControl.None;

    @Column(name = "inventory_account_id")
    private Long inventoryAccountId;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public SubInventoryType getType() { return type; }
    public void setType(SubInventoryType type) { this.type = type; }
    @JsonProperty("isTemporary")
    public boolean isTemporary() { return isTemporary; }
    public void setTemporary(boolean temporary) { isTemporary = temporary; }
    public boolean isQuantityTracked() { return quantityTracked; }
    public void setQuantityTracked(boolean quantityTracked) { this.quantityTracked = quantityTracked; }
    public boolean isAssetInventory() { return assetInventory; }
    public void setAssetInventory(boolean assetInventory) { this.assetInventory = assetInventory; }
    public LocatorControl getLocatorControl() { return locatorControl; }
    public void setLocatorControl(LocatorControl locatorControl) { this.locatorControl = locatorControl; }
    public Long getInventoryAccountId() { return inventoryAccountId; }
    public void setInventoryAccountId(Long inventoryAccountId) { this.inventoryAccountId = inventoryAccountId; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
