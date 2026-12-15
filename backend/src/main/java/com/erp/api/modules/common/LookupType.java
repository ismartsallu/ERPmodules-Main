package com.erp.api.modules.common;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "common_lookup_types", indexes = {
        @Index(name = "ix_common_lookup_types_code", columnList = "code", unique = true)
})
public class LookupType extends AuditableEntity {
    @Column(nullable = false, length = 50, unique = true)
    private String code = "";

    @Column(nullable = false, length = 150)
    private String name = "";

    @Column(name = "is_system", nullable = false)
    @JsonProperty("isSystem")
    private boolean isSystem;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    @JsonProperty("isSystem")
    public boolean isSystem() { return isSystem; }
    public void setSystem(boolean system) { isSystem = system; }
}
