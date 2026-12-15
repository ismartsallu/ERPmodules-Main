package com.erp.api.modules.tax;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "tax_code_accounts", indexes = {
        @Index(name = "ix_tax_code_acct_unique", columnList = "tax_code_id, ledger_id", unique = true)
})
public class TaxCodeAccount extends AuditableEntity {
    @Column(name = "tax_code_id", nullable = false)
    private long taxCodeId;

    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(name = "input_account_id")
    private Long inputAccountId;

    @Column(name = "output_account_id")
    private Long outputAccountId;

    @Column(name = "wht_payable_account_id")
    private Long whtPayableAccountId;

    public long getTaxCodeId() { return taxCodeId; }
    public void setTaxCodeId(long taxCodeId) { this.taxCodeId = taxCodeId; }
    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public Long getInputAccountId() { return inputAccountId; }
    public void setInputAccountId(Long inputAccountId) { this.inputAccountId = inputAccountId; }
    public Long getOutputAccountId() { return outputAccountId; }
    public void setOutputAccountId(Long outputAccountId) { this.outputAccountId = outputAccountId; }
    public Long getWhtPayableAccountId() { return whtPayableAccountId; }
    public void setWhtPayableAccountId(Long whtPayableAccountId) { this.whtPayableAccountId = whtPayableAccountId; }
}
