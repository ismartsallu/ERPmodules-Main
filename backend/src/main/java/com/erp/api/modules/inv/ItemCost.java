package com.erp.api.modules.inv;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "inv_item_costs")
@IdClass(ItemCostId.class)
public class ItemCost {
    @Id
    @Column(name = "cost_pool", nullable = false, length = 40)
    private String costPool = "";

    @Id
    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "unit_cost", nullable = false, precision = 18, scale = 6)
    private BigDecimal unitCost = BigDecimal.ZERO;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getCostPool() { return costPool; }
    public void setCostPool(String costPool) { this.costPool = costPool; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public BigDecimal getUnitCost() { return unitCost; }
    public void setUnitCost(BigDecimal unitCost) { this.unitCost = unitCost; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
