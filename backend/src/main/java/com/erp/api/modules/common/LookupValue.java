package com.erp.api.modules.common;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "common_lookup_values", indexes = {
        @Index(name = "ix_common_lookup_values_type_code", columnList = "type_id, code", unique = true)
})
public class LookupValue extends AuditableEntity {
    @Column(name = "type_id", nullable = false)
    private long typeId;

    @Column(nullable = false, length = 50)
    private String code = "";

    @Column(nullable = false, length = 200)
    private String meaning = "";

    @Column(length = 500)
    private String description;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getTypeId() { return typeId; }
    public void setTypeId(long typeId) { this.typeId = typeId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getMeaning() { return meaning; }
    public void setMeaning(String meaning) { this.meaning = meaning; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
