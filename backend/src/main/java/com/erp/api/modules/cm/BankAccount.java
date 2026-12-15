package com.erp.api.modules.cm;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "cm_company_bank_accounts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cm_bank_acct_num", columnNames = {"bank_id", "account_number"})
})
public class BankAccount extends AuditableEntity {
    @Column(name = "bank_id", nullable = false)
    private long bankId;

    @Column(name = "legal_entity_id", nullable = false)
    private long legalEntityId;

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "account_number", nullable = false, length = 40)
    private String accountNumber = "";

    @Column(length = 34)
    private String iban;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(name = "cash_account_id", nullable = false)
    private long cashAccountId;

    @Column(name = "clearing_account_id")
    private Long clearingAccountId;

    @Column(name = "bank_charges_account_id")
    private Long bankChargesAccountId;

    @Column(name = "payment_file_format", nullable = false, length = 20)
    private String paymentFileFormat = "CSV";

    @Column(name = "next_cheque_number", nullable = false)
    private long nextChequeNumber = 1;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getBankId() { return bankId; }
    public void setBankId(long bankId) { this.bankId = bankId; }
    public long getLegalEntityId() { return legalEntityId; }
    public void setLegalEntityId(long legalEntityId) { this.legalEntityId = legalEntityId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }
    public String getIban() { return iban; }
    public void setIban(String iban) { this.iban = iban; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public long getCashAccountId() { return cashAccountId; }
    public void setCashAccountId(long cashAccountId) { this.cashAccountId = cashAccountId; }
    public Long getClearingAccountId() { return clearingAccountId; }
    public void setClearingAccountId(Long clearingAccountId) { this.clearingAccountId = clearingAccountId; }
    public Long getBankChargesAccountId() { return bankChargesAccountId; }
    public void setBankChargesAccountId(Long bankChargesAccountId) { this.bankChargesAccountId = bankChargesAccountId; }
    public String getPaymentFileFormat() { return paymentFileFormat; }
    public void setPaymentFileFormat(String paymentFileFormat) { this.paymentFileFormat = paymentFileFormat; }
    public long getNextChequeNumber() { return nextChequeNumber; }
    public void setNextChequeNumber(long nextChequeNumber) { this.nextChequeNumber = nextChequeNumber; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
