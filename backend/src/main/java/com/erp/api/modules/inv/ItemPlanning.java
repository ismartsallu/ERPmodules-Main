package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_item_planning", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_item_planning_item", columnNames = "item_id")
})
public class ItemPlanning extends AuditableEntity {
    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "evd_class", length = 1)
    private String evdClass;

    @Column(name = "movement_code", length = 20)
    private String movementCode;

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public String getEvdClass() { return evdClass; }
    public void setEvdClass(String evdClass) { this.evdClass = evdClass; }
    public String getMovementCode() { return movementCode; }
    public void setMovementCode(String movementCode) { this.movementCode = movementCode; }
}
