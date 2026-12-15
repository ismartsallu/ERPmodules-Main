package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_uom_classes", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_uom_classes_code", columnNames = "code")
})
public class UomClass extends AuditableEntity {
    @Column(nullable = false, length = 20)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "base_uom_code", nullable = false, length = 10)
    private String baseUomCode = "";

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBaseUomCode() { return baseUomCode; }
    public void setBaseUomCode(String baseUomCode) { this.baseUomCode = baseUomCode; }
}
