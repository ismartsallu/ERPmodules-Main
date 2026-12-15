package com.erp.api.modules.inv;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "inv_on_hand", indexes = {
        @Index(name = "ix_inv_on_hand_item_org", columnList = "item_id, org_id")
})
@IdClass(OnHandBalanceId.class)
public class OnHandBalance {
    @Id
    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Id
    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Id
    @Column(name = "sub_inventory_id", nullable = false)
    private long subInventoryId;

    @Id
    @Column(name = "locator_id", nullable = false)
    private long locatorId;

    @Id
    @Column(name = "lot_number", nullable = false, length = 80)
    private String lotNumber = "";

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(long subInventoryId) { this.subInventoryId = subInventoryId; }
    public long getLocatorId() { return locatorId; }
    public void setLocatorId(long locatorId) { this.locatorId = locatorId; }
    public String getLotNumber() { return lotNumber; }
    public void setLotNumber(String lotNumber) { this.lotNumber = lotNumber; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
}
