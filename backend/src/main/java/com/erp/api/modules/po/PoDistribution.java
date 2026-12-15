package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "po_distributions", indexes = {
        @Index(name = "ix_po_dist_line", columnList = "po_line_id"),
        @Index(name = "ix_po_dist_req_line", columnList = "requisition_line_id")
})
public class PoDistribution extends AuditableEntity {
    @Column(name = "po_line_id", nullable = false)
    private long poLineId;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "destination_type", nullable = false, length = 20)
    private DestinationType destinationType = DestinationType.Inventory;

    @Column(name = "destination_org_id")
    private Long destinationOrgId;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "charge_account_id", nullable = false)
    private long chargeAccountId;

    @Column(name = "ledger_id", nullable = false)
    private long ledgerId;

    @Column(name = "requisition_line_id")
    private Long requisitionLineId;

    @Column(name = "encumbered_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal encumberedAmount = BigDecimal.ZERO;

    @Column(name = "quantity_delivered", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityDelivered = BigDecimal.ZERO;

    @Column(name = "quantity_billed", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityBilled = BigDecimal.ZERO;

    public long getPoLineId() { return poLineId; }
    public void setPoLineId(long poLineId) { this.poLineId = poLineId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public DestinationType getDestinationType() { return destinationType; }
    public void setDestinationType(DestinationType destinationType) { this.destinationType = destinationType; }
    public Long getDestinationOrgId() { return destinationOrgId; }
    public void setDestinationOrgId(Long destinationOrgId) { this.destinationOrgId = destinationOrgId; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public long getChargeAccountId() { return chargeAccountId; }
    public void setChargeAccountId(long chargeAccountId) { this.chargeAccountId = chargeAccountId; }
    public long getLedgerId() { return ledgerId; }
    public void setLedgerId(long ledgerId) { this.ledgerId = ledgerId; }
    public Long getRequisitionLineId() { return requisitionLineId; }
    public void setRequisitionLineId(Long requisitionLineId) { this.requisitionLineId = requisitionLineId; }
    public BigDecimal getEncumberedAmount() { return encumberedAmount; }
    public void setEncumberedAmount(BigDecimal encumberedAmount) { this.encumberedAmount = encumberedAmount; }
    public BigDecimal getQuantityDelivered() { return quantityDelivered; }
    public void setQuantityDelivered(BigDecimal quantityDelivered) { this.quantityDelivered = quantityDelivered; }
    public BigDecimal getQuantityBilled() { return quantityBilled; }
    public void setQuantityBilled(BigDecimal quantityBilled) { this.quantityBilled = quantityBilled; }
}
