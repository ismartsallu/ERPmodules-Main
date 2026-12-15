package com.erp.api.modules.org;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "org_legal_entities", indexes = {
        @Index(name = "ix_org_legal_entities_code", columnList = "code", unique = true)
})
public class LegalEntity extends AuditableEntity {
    @Column(nullable = false, length = 30, unique = true)
    private String code = "";

    @Column(nullable = false, length = 150)
    private String name = "";

    @Column(name = "cr_number", length = 30)
    private String crNumber;

    @Column(name = "vat_number", length = 30)
    private String vatNumber;

    @Column(name = "functional_currency", nullable = false, length = 3)
    private String functionalCurrency = "";

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCrNumber() { return crNumber; }
    public void setCrNumber(String crNumber) { this.crNumber = crNumber; }
    public String getVatNumber() { return vatNumber; }
    public void setVatNumber(String vatNumber) { this.vatNumber = vatNumber; }
    public String getFunctionalCurrency() { return functionalCurrency; }
    public void setFunctionalCurrency(String functionalCurrency) { this.functionalCurrency = functionalCurrency; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
