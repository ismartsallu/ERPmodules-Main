package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "inv_shipping_networks", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_shipping_networks_from_to", columnNames = {"from_org_id", "to_org_id"})
})
public class ShippingNetwork extends AuditableEntity {
    @Column(name = "from_org_id", nullable = false)
    private long fromOrgId;

    @Column(name = "to_org_id", nullable = false)
    private long toOrgId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_type", nullable = false, length = 20)
    private ShippingTransferType transferType = ShippingTransferType.Direct;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShippingFob fob = ShippingFob.Receipt;

    @Column(name = "in_transit_account_id")
    private Long inTransitAccountId;

    @Column(name = "transfer_charge_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal transferChargePercent = BigDecimal.ZERO;

    @Column(name = "intransit_lead_days", nullable = false)
    private int intransitLeadDays;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getFromOrgId() { return fromOrgId; }
    public void setFromOrgId(long fromOrgId) { this.fromOrgId = fromOrgId; }
    public long getToOrgId() { return toOrgId; }
    public void setToOrgId(long toOrgId) { this.toOrgId = toOrgId; }
    public ShippingTransferType getTransferType() { return transferType; }
    public void setTransferType(ShippingTransferType transferType) { this.transferType = transferType; }
    public ShippingFob getFob() { return fob; }
    public void setFob(ShippingFob fob) { this.fob = fob; }
    public Long getInTransitAccountId() { return inTransitAccountId; }
    public void setInTransitAccountId(Long inTransitAccountId) { this.inTransitAccountId = inTransitAccountId; }
    public BigDecimal getTransferChargePercent() { return transferChargePercent; }
    public void setTransferChargePercent(BigDecimal transferChargePercent) { this.transferChargePercent = transferChargePercent; }
    public int getIntransitLeadDays() { return intransitLeadDays; }
    public void setIntransitLeadDays(int intransitLeadDays) { this.intransitLeadDays = intransitLeadDays; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
