package com.erp.api.modules.customfields;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "custom_attribute_definitions", indexes = {
        @Index(name = "ix_custom_attr_def_type_code", columnList = "entity_type, code", unique = true)
})
public class AttributeDefinition extends AuditableEntity {
    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType = "";

    @Column(nullable = false, length = 50)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String label = "";

    @Enumerated(EnumType.STRING)
    @Column(name = "data_type", nullable = false, length = 20)
    private AttributeType dataType = AttributeType.Text;

    @Column(name = "lookup_type_code", length = 50)
    private String lookupTypeCode;

    @Column(nullable = false)
    private boolean required;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public AttributeType getDataType() { return dataType; }
    public void setDataType(AttributeType dataType) { this.dataType = dataType; }
    public String getLookupTypeCode() { return lookupTypeCode; }
    public void setLookupTypeCode(String lookupTypeCode) { this.lookupTypeCode = lookupTypeCode; }
    public boolean isRequired() { return required; }
    public void setRequired(boolean required) { this.required = required; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
