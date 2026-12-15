package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_item_cross_references", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_xref_type_val", columnNames = {"type", "ref_value"})
})
public class ItemCrossReference extends AuditableEntity {
    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CrossRefType type = CrossRefType.Supplier;

    @Column(name = "ref_value", nullable = false, length = 60)
    @JsonProperty("value")
    private String value = "";

    @Column(name = "party_name", length = 150)
    private String partyName;

    @Column(length = 240)
    private String description;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public CrossRefType getType() { return type; }
    public void setType(CrossRefType type) { this.type = type; }
    @JsonProperty("value")
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
    public String getPartyName() { return partyName; }
    public void setPartyName(String partyName) { this.partyName = partyName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
