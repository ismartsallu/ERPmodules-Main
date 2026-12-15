package com.erp.api.modules.hr;

import com.erp.api.modules.po.EncryptedStringConverter;
import com.erp.api.shared.AuditableEntity;
import com.erp.api.shared.FieldProtector;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "hr_employee_bank_accounts", indexes = {
        @Index(name = "ix_hr_emp_bank_emp", columnList = "employee_id"),
        @Index(name = "ix_hr_emp_bank_hash", columnList = "iban_hash")
})
public class EmployeeBankAccount extends AuditableEntity {
    @Column(name = "employee_id", nullable = false)
    private long employeeId;

    @Column(name = "bank_code", nullable = false, length = 10)
    private String bankCode = "";

    @Column(name = "bank_name", nullable = false, length = 100)
    private String bankName = "";

    @Convert(converter = EncryptedStringConverter.class)
    @JsonIgnore
    @Column(nullable = false, length = 512)
    private String iban = "";

    @Column(name = "iban_last4", nullable = false, length = 4)
    private String ibanLast4 = "";

    @JsonIgnore
    @Column(name = "iban_hash", nullable = false, length = 100)
    private String ibanHash = "";

    @Column(name = "is_primary", nullable = false)
    @JsonProperty("isPrimary")
    private boolean isPrimary = true;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getEmployeeId() { return employeeId; }
    public void setEmployeeId(long employeeId) { this.employeeId = employeeId; }
    public String getBankCode() { return bankCode; }
    public void setBankCode(String bankCode) { this.bankCode = bankCode; }
    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }
    public String getIban() { return iban; }
    public void setIban(String iban) {
        this.iban = iban == null ? "" : iban;
        this.ibanLast4 = this.iban.length() <= 4 ? this.iban : this.iban.substring(this.iban.length() - 4);
        this.ibanHash = FieldProtector.blindIndex(this.iban);
    }
    public String getIbanLast4() { return ibanLast4; }
    public void setIbanLast4(String ibanLast4) { this.ibanLast4 = ibanLast4; }
    public String getIbanHash() { return ibanHash; }
    public void setIbanHash(String ibanHash) { this.ibanHash = ibanHash; }
    @JsonProperty("isPrimary")
    public boolean isPrimary() { return isPrimary; }
    public void setPrimary(boolean primary) { isPrimary = primary; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
