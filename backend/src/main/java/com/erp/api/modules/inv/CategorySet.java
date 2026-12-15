package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_category_sets", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_category_sets_code", columnNames = "code")
})
public class CategorySet extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "is_mandatory", nullable = false)
    @JsonProperty("isMandatory")
    private boolean isMandatory;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    @JsonProperty("isMandatory")
    public boolean isMandatory() { return isMandatory; }
    public void setMandatory(boolean mandatory) { isMandatory = mandatory; }
}
