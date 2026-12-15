package com.erp.api.modules.cm;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "cm_transfers", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cm_transfers_number", columnNames = "number")
}, indexes = {
        @Index(name = "ix_cm_transfers_le_date", columnList = "legal_entity_id, transfer_date")
})
public class BankTransfer extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "legal_entity_id", nullable = false)
    private long legalEntityId;

    @Column(name = "from_bank_account_id", nullable = false)
    private long fromBankAccountId;

    @Column(name = "to_bank_account_id", nullable = false)
    private long toBankAccountId;

    @Column(name = "transfer_date", nullable = false)
    @JsonProperty("date")
    private LocalDate date;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "from_currency", nullable = false, length = 3)
    private String fromCurrency = "";

    @Column(name = "to_currency", nullable = false, length = 3)
    private String toCurrency = "";

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    @Column(name = "functional_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal functionalAmount = BigDecimal.ZERO;

    @Column(length = 100)
    private String reference;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getLegalEntityId() { return legalEntityId; }
    public void setLegalEntityId(long legalEntityId) { this.legalEntityId = legalEntityId; }
    public long getFromBankAccountId() { return fromBankAccountId; }
    public void setFromBankAccountId(long fromBankAccountId) { this.fromBankAccountId = fromBankAccountId; }
    public long getToBankAccountId() { return toBankAccountId; }
    public void setToBankAccountId(long toBankAccountId) { this.toBankAccountId = toBankAccountId; }
    @JsonProperty("date")
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getFromCurrency() { return fromCurrency; }
    public void setFromCurrency(String fromCurrency) { this.fromCurrency = fromCurrency; }
    public String getToCurrency() { return toCurrency; }
    public void setToCurrency(String toCurrency) { this.toCurrency = toCurrency; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public BigDecimal getFunctionalAmount() { return functionalAmount; }
    public void setFunctionalAmount(BigDecimal functionalAmount) { this.functionalAmount = functionalAmount; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
}
