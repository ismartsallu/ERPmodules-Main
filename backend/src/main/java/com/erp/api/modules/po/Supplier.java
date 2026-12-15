package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "po_suppliers", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_suppliers_number", columnNames = "number"),
        @UniqueConstraint(name = "uk_po_suppliers_vat", columnNames = "vat_number")
})
public class Supplier extends AuditableEntity {
    @Column(nullable = false, length = 20)
    private String number = "";

    @Column(nullable = false, length = 150)
    private String name = "";

    @Column(name = "name_ar", length = 150)
    private String nameAr;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SupplierType type = SupplierType.Local;

    @Column(name = "cr_number", length = 40)
    private String crNumber;

    @Column(name = "vat_number", length = 20)
    private String vatNumber;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode = "SA";

    @Column(length = 40)
    private String classification;

    @Column(name = "payment_term_id")
    private Long paymentTermId;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(name = "wht_applicable", nullable = false)
    private boolean whtApplicable;

    @Column(name = "wht_tax_code_id")
    private Long whtTaxCodeId;

    @Column(name = "on_hold", nullable = false)
    private boolean onHold;

    @Column(name = "hold_reason", length = 300)
    private String holdReason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SupplierStatus status = SupplierStatus.Draft;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameAr() { return nameAr; }
    public void setNameAr(String nameAr) { this.nameAr = nameAr; }
    public SupplierType getType() { return type; }
    public void setType(SupplierType type) { this.type = type; }
    public String getCrNumber() { return crNumber; }
    public void setCrNumber(String crNumber) { this.crNumber = crNumber; }
    public String getVatNumber() { return vatNumber; }
    public void setVatNumber(String vatNumber) { this.vatNumber = vatNumber; }
    public String getCountryCode() { return countryCode; }
    public void setCountryCode(String countryCode) { this.countryCode = countryCode; }
    public String getClassification() { return classification; }
    public void setClassification(String classification) { this.classification = classification; }
    public Long getPaymentTermId() { return paymentTermId; }
    public void setPaymentTermId(Long paymentTermId) { this.paymentTermId = paymentTermId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public boolean isWhtApplicable() { return whtApplicable; }
    public void setWhtApplicable(boolean whtApplicable) { this.whtApplicable = whtApplicable; }
    public Long getWhtTaxCodeId() { return whtTaxCodeId; }
    public void setWhtTaxCodeId(Long whtTaxCodeId) { this.whtTaxCodeId = whtTaxCodeId; }
    public boolean isOnHold() { return onHold; }
    public void setOnHold(boolean onHold) { this.onHold = onHold; }
    public String getHoldReason() { return holdReason; }
    public void setHoldReason(String holdReason) { this.holdReason = holdReason; }
    public SupplierStatus getStatus() { return status; }
    public void setStatus(SupplierStatus status) { this.status = status; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
