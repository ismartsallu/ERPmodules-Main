package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "ar_customer_sites", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_cust_sites_code", columnNames = {"customer_id", "code"})
})
public class CustomerSite extends AuditableEntity {
    @Column(name = "customer_id", nullable = false)
    private long customerId;

    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 200)
    private String name = "";

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "address_line1", nullable = false, length = 200)
    private String addressLine1 = "";

    @Column(name = "address_line2", length = 200)
    private String addressLine2;

    @Column(name = "building_number", length = 10)
    private String buildingNumber;

    @Column(name = "additional_number", length = 10)
    private String additionalNumber;

    @Column(length = 100)
    private String district;

    @Column(nullable = false, length = 100)
    private String city = "";

    @Column(length = 100)
    private String region;

    @Column(name = "postal_code", length = 10)
    private String postalCode;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode = "SA";

    @Column(name = "is_bill_to", nullable = false)
    @JsonProperty("isBillTo")
    private boolean isBillTo;

    @Column(name = "is_ship_to", nullable = false)
    @JsonProperty("isShipTo")
    private boolean isShipTo;

    @Column(name = "is_primary", nullable = false)
    @JsonProperty("isPrimary")
    private boolean isPrimary;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getCustomerId() { return customerId; }
    public void setCustomerId(long customerId) { this.customerId = customerId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public String getAddressLine1() { return addressLine1; }
    public void setAddressLine1(String addressLine1) { this.addressLine1 = addressLine1; }
    public String getAddressLine2() { return addressLine2; }
    public void setAddressLine2(String addressLine2) { this.addressLine2 = addressLine2; }
    public String getBuildingNumber() { return buildingNumber; }
    public void setBuildingNumber(String buildingNumber) { this.buildingNumber = buildingNumber; }
    public String getAdditionalNumber() { return additionalNumber; }
    public void setAdditionalNumber(String additionalNumber) { this.additionalNumber = additionalNumber; }
    public String getDistrict() { return district; }
    public void setDistrict(String district) { this.district = district; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getPostalCode() { return postalCode; }
    public void setPostalCode(String postalCode) { this.postalCode = postalCode; }
    public String getCountryCode() { return countryCode; }
    public void setCountryCode(String countryCode) { this.countryCode = countryCode; }
    @JsonProperty("isBillTo")
    public boolean isBillTo() { return isBillTo; }
    public void setBillTo(boolean billTo) { isBillTo = billTo; }
    @JsonProperty("isShipTo")
    public boolean isShipTo() { return isShipTo; }
    public void setShipTo(boolean shipTo) { isShipTo = shipTo; }
    @JsonProperty("isPrimary")
    public boolean isPrimary() { return isPrimary; }
    public void setPrimary(boolean primary) { isPrimary = primary; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
