package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ar_setups", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_setups_ou", columnNames = "operating_unit_id")
})
public class ArSetup extends AuditableEntity {
    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "receivable_account_id", nullable = false)
    private long receivableAccountId;

    @Column(name = "revenue_account_id", nullable = false)
    private long revenueAccountId;

    @Column(name = "freight_revenue_account_id", nullable = false)
    private long freightRevenueAccountId;

    @Column(name = "unapplied_account_id", nullable = false)
    private long unappliedAccountId;

    @Column(name = "write_off_account_id", nullable = false)
    private long writeOffAccountId;

    @Column(name = "exchange_gain_account_id", nullable = false)
    private long exchangeGainAccountId;

    @Column(name = "exchange_loss_account_id", nullable = false)
    private long exchangeLossAccountId;

    @Column(name = "default_payment_term_id")
    private Long defaultPaymentTermId;

    @Column(name = "write_off_approval_limit", nullable = false, precision = 18, scale = 2)
    private BigDecimal writeOffApprovalLimit = BigDecimal.ZERO;

    @Column(name = "small_balance_limit", nullable = false, precision = 18, scale = 2)
    private BigDecimal smallBalanceLimit = BigDecimal.ZERO;

    @Column(name = "credit_check_enabled", nullable = false)
    private boolean creditCheckEnabled = true;

    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getReceivableAccountId() { return receivableAccountId; }
    public void setReceivableAccountId(long receivableAccountId) { this.receivableAccountId = receivableAccountId; }
    public long getRevenueAccountId() { return revenueAccountId; }
    public void setRevenueAccountId(long revenueAccountId) { this.revenueAccountId = revenueAccountId; }
    public long getFreightRevenueAccountId() { return freightRevenueAccountId; }
    public void setFreightRevenueAccountId(long freightRevenueAccountId) { this.freightRevenueAccountId = freightRevenueAccountId; }
    public long getUnappliedAccountId() { return unappliedAccountId; }
    public void setUnappliedAccountId(long unappliedAccountId) { this.unappliedAccountId = unappliedAccountId; }
    public long getWriteOffAccountId() { return writeOffAccountId; }
    public void setWriteOffAccountId(long writeOffAccountId) { this.writeOffAccountId = writeOffAccountId; }
    public long getExchangeGainAccountId() { return exchangeGainAccountId; }
    public void setExchangeGainAccountId(long exchangeGainAccountId) { this.exchangeGainAccountId = exchangeGainAccountId; }
    public long getExchangeLossAccountId() { return exchangeLossAccountId; }
    public void setExchangeLossAccountId(long exchangeLossAccountId) { this.exchangeLossAccountId = exchangeLossAccountId; }
    public Long getDefaultPaymentTermId() { return defaultPaymentTermId; }
    public void setDefaultPaymentTermId(Long defaultPaymentTermId) { this.defaultPaymentTermId = defaultPaymentTermId; }
    public BigDecimal getWriteOffApprovalLimit() { return writeOffApprovalLimit; }
    public void setWriteOffApprovalLimit(BigDecimal writeOffApprovalLimit) { this.writeOffApprovalLimit = writeOffApprovalLimit; }
    public BigDecimal getSmallBalanceLimit() { return smallBalanceLimit; }
    public void setSmallBalanceLimit(BigDecimal smallBalanceLimit) { this.smallBalanceLimit = smallBalanceLimit; }
    public boolean isCreditCheckEnabled() { return creditCheckEnabled; }
    public void setCreditCheckEnabled(boolean creditCheckEnabled) { this.creditCheckEnabled = creditCheckEnabled; }
}
