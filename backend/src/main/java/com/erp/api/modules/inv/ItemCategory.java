package com.erp.api.modules.inv;

import jakarta.persistence.*;

@Entity
@Table(name = "inv_item_categories")
@IdClass(ItemCategoryId.class)
public class ItemCategory {
    @Id
    @Column(name = "item_id")
    private long itemId;

    @Id
    @Column(name = "category_set_id")
    private long categorySetId;

    @Column(name = "category_id", nullable = false)
    private long categoryId;

    public ItemCategory() {}
    public ItemCategory(long itemId, long categorySetId, long categoryId) {
        this.itemId = itemId;
        this.categorySetId = categorySetId;
        this.categoryId = categoryId;
    }

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getCategorySetId() { return categorySetId; }
    public void setCategorySetId(long categorySetId) { this.categorySetId = categorySetId; }
    public long getCategoryId() { return categoryId; }
    public void setCategoryId(long categoryId) { this.categoryId = categoryId; }
}
