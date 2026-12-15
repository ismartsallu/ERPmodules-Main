package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_orgs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_orgs_code", columnNames = "code")
})
public class InventoryOrg extends AuditableEntity {
    @Column(nullable = false, length = 10)
    private String code = "";

    @Column(nullable = false, length = 150)
    private String name = "";

    @Column(name = "legal_entity_id", nullable = false)
    private long legalEntityId;

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(name = "location_id")
    private Long locationId;

    @Column(name = "is_item_master", nullable = false)
    @JsonProperty("isItemMaster")
    private boolean isItemMaster;

    @Column(name = "cost_group", length = 30)
    private String costGroup;

    @Column(name = "allow_negative_stock", nullable = false)
    private boolean allowNegativeStock;

    @Column(name = "inventory_account_id")
    private Long inventoryAccountId;

    @Column(name = "receiving_account_id")
    private Long receivingAccountId;

    @Column(name = "cogs_account_id")
    private Long cogsAccountId;

    @Column(name = "adjustment_account_id")
    private Long adjustmentAccountId;

    @Column(name = "in_transit_account_id")
    private Long inTransitAccountId;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public long getLegalEntityId() { return legalEntityId; }
    public void setLegalEntityId(long legalEntityId) { this.legalEntityId = legalEntityId; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public Long getLocationId() { return locationId; }
    public void setLocationId(Long locationId) { this.locationId = locationId; }
    @JsonProperty("isItemMaster")
    public boolean isItemMaster() { return isItemMaster; }
    public void setItemMaster(boolean itemMaster) { isItemMaster = itemMaster; }
    public String getCostGroup() { return costGroup; }
    public void setCostGroup(String costGroup) { this.costGroup = costGroup; }
    public boolean isAllowNegativeStock() { return allowNegativeStock; }
    public void setAllowNegativeStock(boolean allowNegativeStock) { this.allowNegativeStock = allowNegativeStock; }
    public Long getInventoryAccountId() { return inventoryAccountId; }
    public void setInventoryAccountId(Long inventoryAccountId) { this.inventoryAccountId = inventoryAccountId; }
    public Long getReceivingAccountId() { return receivingAccountId; }
    public void setReceivingAccountId(Long receivingAccountId) { this.receivingAccountId = receivingAccountId; }
    public Long getCogsAccountId() { return cogsAccountId; }
    public void setCogsAccountId(Long cogsAccountId) { this.cogsAccountId = cogsAccountId; }
    public Long getAdjustmentAccountId() { return adjustmentAccountId; }
    public void setAdjustmentAccountId(Long adjustmentAccountId) { this.adjustmentAccountId = adjustmentAccountId; }
    public Long getInTransitAccountId() { return inTransitAccountId; }
    public void setInTransitAccountId(Long inTransitAccountId) { this.inTransitAccountId = inTransitAccountId; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
