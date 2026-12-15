package com.erp.api.modules.inv;

import java.io.Serializable;
import java.util.Objects;

public class ItemCategoryId implements Serializable {
    private long itemId;
    private long categorySetId;

    public ItemCategoryId() {}
    public ItemCategoryId(long itemId, long categorySetId) {
        this.itemId = itemId;
        this.categorySetId = categorySetId;
    }

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getCategorySetId() { return categorySetId; }
    public void setCategorySetId(long categorySetId) { this.categorySetId = categorySetId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ItemCategoryId that)) return false;
        return itemId == that.itemId && categorySetId == that.categorySetId;
    }

    @Override
    public int hashCode() { return Objects.hash(itemId, categorySetId); }
}
