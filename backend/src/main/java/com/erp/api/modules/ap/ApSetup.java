package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ap_setups", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ap_setups_ou", columnNames = "operating_unit_id")
})
public class ApSetup extends AuditableEntity {
    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "liability_account_id", nullable = false)
    private long liabilityAccountId;

    @Column(name = "prepayment_account_id", nullable = false)
    private long prepaymentAccountId;

    @Column(name = "price_variance_account_id", nullable = false)
    private long priceVarianceAccountId;

    @Column(name = "discount_taken_account_id", nullable = false)
    private long discountTakenAccountId;

    @Column(name = "exchange_gain_account_id", nullable = false)
    private long exchangeGainAccountId;

    @Column(name = "exchange_loss_account_id", nullable = false)
    private long exchangeLossAccountId;

    @Column(name = "qty_tolerance_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal qtyTolerancePercent = BigDecimal.valueOf(5);

    @Column(name = "price_tolerance_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal priceTolerancePercent = BigDecimal.valueOf(5);

    @Column(name = "amount_tolerance_abs", nullable = false, precision = 18, scale = 2)
    private BigDecimal amountToleranceAbs = BigDecimal.valueOf(100);

    @Column(name = "invoice_approval_threshold", precision = 18, scale = 2)
    private BigDecimal invoiceApprovalThreshold;

    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getLiabilityAccountId() { return liabilityAccountId; }
    public void setLiabilityAccountId(long liabilityAccountId) { this.liabilityAccountId = liabilityAccountId; }
    public long getPrepaymentAccountId() { return prepaymentAccountId; }
    public void setPrepaymentAccountId(long prepaymentAccountId) { this.prepaymentAccountId = prepaymentAccountId; }
    public long getPriceVarianceAccountId() { return priceVarianceAccountId; }
    public void setPriceVarianceAccountId(long priceVarianceAccountId) { this.priceVarianceAccountId = priceVarianceAccountId; }
    public long getDiscountTakenAccountId() { return discountTakenAccountId; }
    public void setDiscountTakenAccountId(long discountTakenAccountId) { this.discountTakenAccountId = discountTakenAccountId; }
    public long getExchangeGainAccountId() { return exchangeGainAccountId; }
    public void setExchangeGainAccountId(long exchangeGainAccountId) { this.exchangeGainAccountId = exchangeGainAccountId; }
    public long getExchangeLossAccountId() { return exchangeLossAccountId; }
    public void setExchangeLossAccountId(long exchangeLossAccountId) { this.exchangeLossAccountId = exchangeLossAccountId; }
    public BigDecimal getQtyTolerancePercent() { return qtyTolerancePercent; }
    public void setQtyTolerancePercent(BigDecimal qtyTolerancePercent) { this.qtyTolerancePercent = qtyTolerancePercent; }
    public BigDecimal getPriceTolerancePercent() { return priceTolerancePercent; }
    public void setPriceTolerancePercent(BigDecimal priceTolerancePercent) { this.priceTolerancePercent = priceTolerancePercent; }
    public BigDecimal getAmountToleranceAbs() { return amountToleranceAbs; }
    public void setAmountToleranceAbs(BigDecimal amountToleranceAbs) { this.amountToleranceAbs = amountToleranceAbs; }
    public BigDecimal getInvoiceApprovalThreshold() { return invoiceApprovalThreshold; }
    public void setInvoiceApprovalThreshold(BigDecimal invoiceApprovalThreshold) { this.invoiceApprovalThreshold = invoiceApprovalThreshold; }
}
