package com.erp.api.modules.inv;

import java.io.Serializable;
import java.util.Objects;

public class ItemCostId implements Serializable {
    private String costPool = "";
    private long itemId;

    public ItemCostId() {}
    public ItemCostId(String costPool, long itemId) {
        this.costPool = costPool;
        this.itemId = itemId;
    }

    public String getCostPool() { return costPool; }
    public void setCostPool(String costPool) { this.costPool = costPool; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ItemCostId that)) return false;
        return itemId == that.itemId && Objects.equals(costPool, that.costPool);
    }

    @Override
    public int hashCode() { return Objects.hash(costPool, itemId); }
}
