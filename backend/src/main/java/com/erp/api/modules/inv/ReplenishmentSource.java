package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_replenishment_sources", indexes = {
        @Index(name = "ix_inv_repl_src_tuple", columnList = "org_id, sub_inventory_id, item_id")
})
public class ReplenishmentSource extends AuditableEntity {
    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "item_id")
    private Long itemId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private ReplenishmentSourceType sourceType = ReplenishmentSourceType.Supplier;

    @Column(name = "source_org_id")
    private Long sourceOrgId;

    @Column(name = "source_sub_inventory_id")
    private Long sourceSubInventoryId;

    @Column(name = "supplier_id")
    private Long supplierId;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public ReplenishmentSourceType getSourceType() { return sourceType; }
    public void setSourceType(ReplenishmentSourceType sourceType) { this.sourceType = sourceType; }
    public Long getSourceOrgId() { return sourceOrgId; }
    public void setSourceOrgId(Long sourceOrgId) { this.sourceOrgId = sourceOrgId; }
    public Long getSourceSubInventoryId() { return sourceSubInventoryId; }
    public void setSourceSubInventoryId(Long sourceSubInventoryId) { this.sourceSubInventoryId = sourceSubInventoryId; }
    public Long getSupplierId() { return supplierId; }
    public void setSupplierId(Long supplierId) { this.supplierId = supplierId; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
