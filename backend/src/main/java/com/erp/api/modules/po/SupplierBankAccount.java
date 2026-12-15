package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import com.erp.api.shared.FieldProtector;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "po_bank_accounts", indexes = {
        @Index(name = "ix_po_bank_accounts_sup", columnList = "supplier_id"),
        @Index(name = "ix_po_bank_accounts_iban_hash", columnList = "iban_hash")
})
public class SupplierBankAccount extends AuditableEntity {
    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(name = "site_id")
    private Long siteId;

    @Column(name = "bank_name", nullable = false, length = 120)
    private String bankName = "";

    @Column(name = "account_name", nullable = false, length = 120)
    private String accountName = "";

    @Convert(converter = EncryptedStringConverter.class)
    @JsonIgnore
    @Column(name = "account_number", nullable = false, length = 512)
    private String accountNumber = "";

    @Convert(converter = EncryptedStringConverter.class)
    @JsonIgnore
    @Column(nullable = false, length = 512)
    private String iban = "";

    @Column(nullable = false, length = 4)
    private String last4 = "";

    @Column(name = "iban_last4", nullable = false, length = 4)
    private String ibanLast4 = "";

    @JsonIgnore
    @Column(name = "iban_hash", nullable = false, length = 64)
    private String ibanHash = "";

    @Column(name = "swift_code", length = 15)
    private String swiftCode;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(name = "is_primary", nullable = false)
    @JsonProperty("isPrimary")
    private boolean isPrimary;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BankAccountStatus status = BankAccountStatus.PendingApproval;

    private static String tail(String v) {
        if (v == null) return "";
        return v.length() <= 4 ? v : v.substring(v.length() - 4);
    }

    public SupplierBankAccount withLast4() {
        if (last4 == null || last4.isEmpty()) last4 = tail(accountNumber);
        if (ibanLast4 == null || ibanLast4.isEmpty()) ibanLast4 = tail(iban);
        return this;
    }

    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }
    public String getAccountName() { return accountName; }
    public void setAccountName(String accountName) { this.accountName = accountName; }
    @JsonIgnore
    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) {
        this.accountNumber = accountNumber == null ? "" : accountNumber;
        this.last4 = tail(this.accountNumber);
    }
    @JsonIgnore
    public String getIban() { return iban; }
    public void setIban(String iban) {
        this.iban = iban == null ? "" : iban;
        this.ibanLast4 = tail(this.iban);
        this.ibanHash = FieldProtector.blindIndex(this.iban);
    }
    public String getLast4() { return last4; }
    public void setLast4(String last4) { this.last4 = last4 == null ? "" : last4; }
    public String getIbanLast4() { return ibanLast4; }
    public void setIbanLast4(String ibanLast4) { this.ibanLast4 = ibanLast4 == null ? "" : ibanLast4; }
    @JsonIgnore
    public String getIbanHash() { return ibanHash; }
    public void setIbanHash(String ibanHash) { this.ibanHash = ibanHash == null ? "" : ibanHash; }
    public String getSwiftCode() { return swiftCode; }
    public void setSwiftCode(String swiftCode) { this.swiftCode = swiftCode; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    @JsonProperty("isPrimary")
    public boolean isPrimary() { return isPrimary; }
    public void setPrimary(boolean primary) { isPrimary = primary; }
    public BankAccountStatus getStatus() { return status; }
    public void setStatus(BankAccountStatus status) { this.status = status; }
}
