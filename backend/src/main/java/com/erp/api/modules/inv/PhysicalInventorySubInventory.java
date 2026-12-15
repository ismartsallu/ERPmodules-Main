package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_physical_inventory_subinventories", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_phys_sub_tuple", columnNames = {"physical_inventory_id", "sub_inventory_id"})
})
public class PhysicalInventorySubInventory extends AuditableEntity {
    @Column(name = "physical_inventory_id", nullable = false)
    private long physicalInventoryId;

    @Column(name = "sub_inventory_id", nullable = false)
    private long subInventoryId;

    public PhysicalInventorySubInventory() {}
    public PhysicalInventorySubInventory(long physicalInventoryId, long subInventoryId) {
        this.physicalInventoryId = physicalInventoryId;
        this.subInventoryId = subInventoryId;
    }

    public long getPhysicalInventoryId() { return physicalInventoryId; }
    public void setPhysicalInventoryId(long physicalInventoryId) { this.physicalInventoryId = physicalInventoryId; }
    public long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(long subInventoryId) { this.subInventoryId = subInventoryId; }
}
