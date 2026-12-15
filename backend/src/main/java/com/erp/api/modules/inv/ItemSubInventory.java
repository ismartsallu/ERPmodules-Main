package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "inv_item_sub_inventories", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_item_subinv_tuple", columnNames = {"item_id", "org_id", "sub_inventory_id"})
})
public class ItemSubInventory extends AuditableEntity {
    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(name = "sub_inventory_id", nullable = false)
    private long subInventoryId;

    @Column(name = "min_qty", precision = 18, scale = 4)
    private BigDecimal minQty;

    @Column(name = "max_qty", precision = 18, scale = 4)
    private BigDecimal maxQty;

    @Column(name = "fixed_lot_multiple", precision = 18, scale = 4)
    private BigDecimal fixedLotMultiple;

    @Column(name = "min_order_qty", precision = 18, scale = 4)
    private BigDecimal minOrderQty;

    @Column(name = "max_order_qty", precision = 18, scale = 4)
    private BigDecimal maxOrderQty;

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(long subInventoryId) { this.subInventoryId = subInventoryId; }
    public BigDecimal getMinQty() { return minQty; }
    public void setMinQty(BigDecimal minQty) { this.minQty = minQty; }
    public BigDecimal getMaxQty() { return maxQty; }
    public void setMaxQty(BigDecimal maxQty) { this.maxQty = maxQty; }
    public BigDecimal getFixedLotMultiple() { return fixedLotMultiple; }
    public void setFixedLotMultiple(BigDecimal fixedLotMultiple) { this.fixedLotMultiple = fixedLotMultiple; }
    public BigDecimal getMinOrderQty() { return minOrderQty; }
    public void setMinOrderQty(BigDecimal minOrderQty) { this.minOrderQty = minOrderQty; }
    public BigDecimal getMaxOrderQty() { return maxOrderQty; }
    public void setMaxOrderQty(BigDecimal maxOrderQty) { this.maxOrderQty = maxOrderQty; }
}
