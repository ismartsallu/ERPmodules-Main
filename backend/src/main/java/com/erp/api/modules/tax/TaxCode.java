package com.erp.api.modules.tax;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "tax_codes", indexes = {
        @Index(name = "ix_tax_codes_code", columnList = "code", unique = true)
})
public class TaxCode extends AuditableEntity {
    @Column(nullable = false, length = 30, unique = true)
    private String code = "";

    @Column(nullable = false, length = 150)
    private String name = "";

    @Enumerated(EnumType.STRING)
    @Column(name = "tax_type", nullable = false, length = 10)
    private TaxKind taxType = TaxKind.Vat;

    @Column(nullable = false, length = 50)
    private String category = "";

    @Column(name = "recoverable_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal recoverablePercent = BigDecimal.valueOf(100);

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    @Column(name = "input_account_id")
    private Long inputAccountId;

    @Column(name = "output_account_id")
    private Long outputAccountId;

    @Column(name = "wht_payable_account_id")
    private Long whtPayableAccountId;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public TaxKind getTaxType() { return taxType; }
    public void setTaxType(TaxKind taxType) { this.taxType = taxType; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getRecoverablePercent() { return recoverablePercent; }
    public void setRecoverablePercent(BigDecimal recoverablePercent) { this.recoverablePercent = recoverablePercent; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
    public Long getInputAccountId() { return inputAccountId; }
    public void setInputAccountId(Long inputAccountId) { this.inputAccountId = inputAccountId; }
    public Long getOutputAccountId() { return outputAccountId; }
    public void setOutputAccountId(Long outputAccountId) { this.outputAccountId = outputAccountId; }
    public Long getWhtPayableAccountId() { return whtPayableAccountId; }
    public void setWhtPayableAccountId(Long whtPayableAccountId) { this.whtPayableAccountId = whtPayableAccountId; }
}
