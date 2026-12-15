package com.erp.api.modules.ar;

import com.erp.api.modules.zatca.ZatcaInvoiceKind;
import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ar_customers", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_customers_number", columnNames = "number")
}, indexes = {
        @Index(name = "ix_ar_customers_name", columnList = "name"),
        @Index(name = "ix_ar_customers_vat", columnList = "vat_number")
})
public class Customer extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(nullable = false, length = 200)
    private String name = "";

    @Column(name = "name_ar", length = 200)
    private String nameAr;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CustomerType type = CustomerType.Organization;

    @Column(name = "customer_class", length = 30)
    private String customerClass;

    @Column(name = "cr_number", length = 30)
    private String crNumber;

    @Column(name = "vat_number", length = 30)
    private String vatNumber;

    @Column(name = "national_id", length = 30)
    private String nationalId;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode = "SA";

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(name = "payment_term_id")
    private Long paymentTermId;

    @Column(name = "credit_limit", precision = 18, scale = 2)
    private BigDecimal creditLimit;

    @Column(name = "credit_hold", nullable = false)
    private boolean creditHold;

    @Column(name = "credit_hold_reason", length = 500)
    private String creditHoldReason;

    @Column(name = "dunning_enabled", nullable = false)
    private boolean dunningEnabled = true;

    @Column(name = "default_tax_code", length = 30)
    private String defaultTaxCode;

    @Column(name = "default_price_list_id")
    private Long defaultPriceListId;

    @Enumerated(EnumType.STRING)
    @Column(name = "invoice_kind", nullable = false, length = 20)
    private ZatcaInvoiceKind invoiceKind = ZatcaInvoiceKind.Standard;

    @Column(name = "collector_user_id")
    private Long collectorUserId;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameAr() { return nameAr; }
    public void setNameAr(String nameAr) { this.nameAr = nameAr; }
    public CustomerType getType() { return type; }
    public void setType(CustomerType type) { this.type = type; }
    public String getCustomerClass() { return customerClass; }
    public void setCustomerClass(String customerClass) { this.customerClass = customerClass; }
    public String getCrNumber() { return crNumber; }
    public void setCrNumber(String crNumber) { this.crNumber = crNumber; }
    public String getVatNumber() { return vatNumber; }
    public void setVatNumber(String vatNumber) { this.vatNumber = vatNumber; }
    public String getNationalId() { return nationalId; }
    public void setNationalId(String nationalId) { this.nationalId = nationalId; }
    public String getCountryCode() { return countryCode; }
    public void setCountryCode(String countryCode) { this.countryCode = countryCode; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public Long getPaymentTermId() { return paymentTermId; }
    public void setPaymentTermId(Long paymentTermId) { this.paymentTermId = paymentTermId; }
    public BigDecimal getCreditLimit() { return creditLimit; }
    public void setCreditLimit(BigDecimal creditLimit) { this.creditLimit = creditLimit; }
    public boolean isCreditHold() { return creditHold; }
    public void setCreditHold(boolean creditHold) { this.creditHold = creditHold; }
    public String getCreditHoldReason() { return creditHoldReason; }
    public void setCreditHoldReason(String creditHoldReason) { this.creditHoldReason = creditHoldReason; }
    public boolean isDunningEnabled() { return dunningEnabled; }
    public void setDunningEnabled(boolean dunningEnabled) { this.dunningEnabled = dunningEnabled; }
    public String getDefaultTaxCode() { return defaultTaxCode; }
    public void setDefaultTaxCode(String defaultTaxCode) { this.defaultTaxCode = defaultTaxCode; }
    public Long getDefaultPriceListId() { return defaultPriceListId; }
    public void setDefaultPriceListId(Long defaultPriceListId) { this.defaultPriceListId = defaultPriceListId; }
    public ZatcaInvoiceKind getInvoiceKind() { return invoiceKind; }
    public void setInvoiceKind(ZatcaInvoiceKind invoiceKind) { this.invoiceKind = invoiceKind; }
    public Long getCollectorUserId() { return collectorUserId; }
    public void setCollectorUserId(Long collectorUserId) { this.collectorUserId = collectorUserId; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
