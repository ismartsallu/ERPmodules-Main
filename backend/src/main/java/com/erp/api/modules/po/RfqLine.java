package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "po_rfq_lines", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_rfq_lines_rfq_num", columnNames = {"rfq_id", "line_number"})
})
public class RfqLine extends AuditableEntity {
    @Column(name = "rfq_id", nullable = false)
    private long rfqId;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Column(name = "item_id")
    private Long itemId;

    @Column(nullable = false, length = 500)
    private String description = "";

    @Column(name = "uom_id", nullable = false)
    private long uomId;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "need_by_date")
    private LocalDate needByDate;

    @Column(name = "requisition_line_id")
    private Long requisitionLineId;

    @Column(name = "destination_org_id")
    private Long destinationOrgId;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "charge_account_id")
    private Long chargeAccountId;

    @Column(name = "awarded_supplier_id")
    private Long awardedSupplierId;

    @Column(name = "award_reason", length = 500)
    private String awardReason;

    @Column(name = "po_id")
    private Long poId;

    public long getRfqId() { return rfqId; }
    public void setRfqId(long rfqId) { this.rfqId = rfqId; }
    public int getLineNumber() { return lineNumber; }
    public void setLineNumber(int lineNumber) { this.lineNumber = lineNumber; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public long getUomId() { return uomId; }
    public void setUomId(long uomId) { this.uomId = uomId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public LocalDate getNeedByDate() { return needByDate; }
    public void setNeedByDate(LocalDate needByDate) { this.needByDate = needByDate; }
    public Long getRequisitionLineId() { return requisitionLineId; }
    public void setRequisitionLineId(Long requisitionLineId) { this.requisitionLineId = requisitionLineId; }
    public Long getDestinationOrgId() { return destinationOrgId; }
    public void setDestinationOrgId(Long destinationOrgId) { this.destinationOrgId = destinationOrgId; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public Long getChargeAccountId() { return chargeAccountId; }
    public void setChargeAccountId(Long chargeAccountId) { this.chargeAccountId = chargeAccountId; }
    public Long getAwardedSupplierId() { return awardedSupplierId; }
    public void setAwardedSupplierId(Long awardedSupplierId) { this.awardedSupplierId = awardedSupplierId; }
    public String getAwardReason() { return awardReason; }
    public void setAwardReason(String awardReason) { this.awardReason = awardReason; }
    public Long getPoId() { return poId; }
    public void setPoId(Long poId) { this.poId = poId; }
}
