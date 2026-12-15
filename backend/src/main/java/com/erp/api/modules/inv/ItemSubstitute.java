package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_item_substitutes", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_substitutes_pair", columnNames = {"item_id", "substitute_item_id"})
})
public class ItemSubstitute extends AuditableEntity {
    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "substitute_item_id", nullable = false)
    private long substituteItemId;

    @Column(nullable = false)
    private int priority = 1;

    @Column(nullable = false)
    private boolean reciprocal;

    @Column(length = 300)
    private String notes;

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getSubstituteItemId() { return substituteItemId; }
    public void setSubstituteItemId(long substituteItemId) { this.substituteItemId = substituteItemId; }
    public int getPriority() { return priority; }
    public void setPriority(int priority) { this.priority = priority; }
    public boolean isReciprocal() { return reciprocal; }
    public void setReciprocal(boolean reciprocal) { this.reciprocal = reciprocal; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
