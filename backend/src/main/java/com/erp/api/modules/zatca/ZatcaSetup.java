package com.erp.api.modules.zatca;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "zatca_setups", indexes = {
        @Index(name = "ix_zatca_setup_le", columnList = "legal_entity_id", unique = true)
})
public class ZatcaSetup extends AuditableEntity {
    @Column(name = "legal_entity_id", nullable = false, unique = true)
    private long legalEntityId;

    @Column(name = "seller_name_ar", nullable = false, length = 200)
    private String sellerNameAr = "";

    @Column(name = "street_name", nullable = false, length = 200)
    private String streetName = "";

    @Column(name = "building_number", nullable = false, length = 10)
    private String buildingNumber = "";

    @Column(name = "additional_number", length = 10)
    private String additionalNumber;

    @Column(nullable = false, length = 100)
    private String district = "";

    @Column(nullable = false, length = 100)
    private String city = "";

    @Column(name = "postal_code", nullable = false, length = 10)
    private String postalCode = "";

    @Column(length = 100)
    private String region;

    @Column(name = "business_category", nullable = false, length = 100)
    private String businessCategory = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ZatcaEnvironment environment = ZatcaEnvironment.Sandbox;

    @Column(name = "is_enabled", nullable = false)
    @JsonProperty("isEnabled")
    private boolean isEnabled;

    public long getLegalEntityId() { return legalEntityId; }
    public void setLegalEntityId(long legalEntityId) { this.legalEntityId = legalEntityId; }
    public String getSellerNameAr() { return sellerNameAr; }
    public void setSellerNameAr(String sellerNameAr) { this.sellerNameAr = sellerNameAr; }
    public String getStreetName() { return streetName; }
    public void setStreetName(String streetName) { this.streetName = streetName; }
    public String getBuildingNumber() { return buildingNumber; }
    public void setBuildingNumber(String buildingNumber) { this.buildingNumber = buildingNumber; }
    public String getAdditionalNumber() { return additionalNumber; }
    public void setAdditionalNumber(String additionalNumber) { this.additionalNumber = additionalNumber; }
    public String getDistrict() { return district; }
    public void setDistrict(String district) { this.district = district; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getPostalCode() { return postalCode; }
    public void setPostalCode(String postalCode) { this.postalCode = postalCode; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getBusinessCategory() { return businessCategory; }
    public void setBusinessCategory(String businessCategory) { this.businessCategory = businessCategory; }
    public ZatcaEnvironment getEnvironment() { return environment; }
    public void setEnvironment(ZatcaEnvironment environment) { this.environment = environment; }
    @JsonProperty("isEnabled")
    public boolean isEnabled() { return isEnabled; }
    public void setEnabled(boolean enabled) { isEnabled = enabled; }
}
