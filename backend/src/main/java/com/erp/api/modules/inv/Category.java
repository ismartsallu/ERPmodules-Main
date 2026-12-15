package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_categories", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_categories_set_code", columnNames = {"category_set_id", "code"})
})
public class Category extends AuditableEntity {
    @Column(name = "category_set_id", nullable = false)
    private long categorySetId;

    @Column(nullable = false, length = 60)
    private String code = "";

    @Column(nullable = false, length = 150)
    private String description = "";

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getCategorySetId() { return categorySetId; }
    public void setCategorySetId(long categorySetId) { this.categorySetId = categorySetId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
