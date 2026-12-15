package com.erp.api.modules.cm;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "cm_banks", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cm_banks_code", columnNames = "code")
})
public class Bank extends AuditableEntity {
    @Column(nullable = false, length = 20)
    private String code = "";

    @Column(nullable = false, length = 150)
    private String name = "";

    @Column(name = "name_ar", length = 150)
    private String nameAr;

    @Column(name = "swift_code", length = 11)
    private String swiftCode;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode = "SA";

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameAr() { return nameAr; }
    public void setNameAr(String nameAr) { this.nameAr = nameAr; }
    public String getSwiftCode() { return swiftCode; }
    public void setSwiftCode(String swiftCode) { this.swiftCode = swiftCode; }
    public String getCountryCode() { return countryCode; }
    public void setCountryCode(String countryCode) { this.countryCode = countryCode; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
