package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "po_sites", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_sites_sup_code_ou", columnNames = {"supplier_id", "code", "operating_unit_id"})
})
public class SupplierSite extends AuditableEntity {
    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 120)
    private String name = "";

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "address_line1", nullable = false, length = 200)
    private String addressLine1 = "";

    @Column(name = "address_line2", length = 200)
    private String addressLine2;

    @Column(nullable = false, length = 80)
    private String city = "";

    @Column(length = 80)
    private String region;

    @Column(name = "postal_code", length = 20)
    private String postalCode;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode = "SA";

    @Column(name = "is_purchasing", nullable = false)
    @JsonProperty("isPurchasing")
    private boolean isPurchasing;

    @Column(name = "is_pay", nullable = false)
    @JsonProperty("isPay")
    private boolean isPay;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    @Column(name = "liability_account_id")
    private Long liabilityAccountId;

    @Column(name = "pay_on_receipt", nullable = false)
    private boolean payOnReceipt;

    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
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
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getPostalCode() { return postalCode; }
    public void setPostalCode(String postalCode) { this.postalCode = postalCode; }
    public String getCountryCode() { return countryCode; }
    public void setCountryCode(String countryCode) { this.countryCode = countryCode; }
    @JsonProperty("isPurchasing")
    public boolean isPurchasing() { return isPurchasing; }
    public void setPurchasing(boolean purchasing) { isPurchasing = purchasing; }
    @JsonProperty("isPay")
    public boolean isPay() { return isPay; }
    public void setPay(boolean pay) { isPay = pay; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public Long getLiabilityAccountId() { return liabilityAccountId; }
    public void setLiabilityAccountId(Long liabilityAccountId) { this.liabilityAccountId = liabilityAccountId; }
    public boolean isPayOnReceipt() { return payOnReceipt; }
    public void setPayOnReceipt(boolean payOnReceipt) { this.payOnReceipt = payOnReceipt; }
}
