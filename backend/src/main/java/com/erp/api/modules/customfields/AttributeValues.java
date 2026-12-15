package com.erp.api.modules.customfields;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "custom_attribute_values", indexes = {
        @Index(name = "ix_custom_attr_val_type_id", columnList = "entity_type, entity_id", unique = true)
})
public class AttributeValues extends AuditableEntity {
    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType = "";

    @Column(name = "entity_id", nullable = false)
    private long entityId;

    @Column(name = "values_json", nullable = false, columnDefinition = "LONGTEXT")
    private String values = "{}";

    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }
    public long getEntityId() { return entityId; }
    public void setEntityId(long entityId) { this.entityId = entityId; }
    public String getValues() { return values; }
    public void setValues(String values) { this.values = values; }
}
