package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "po_requisition_lines", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_req_lines_req_num", columnNames = {"requisition_id", "line_number"})
})
public class RequisitionLine extends AuditableEntity {
    @Column(name = "requisition_id", nullable = false)
    private long requisitionId;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Column(name = "item_id")
    private Long itemId;

    @Column(name = "category_id")
    private Long categoryId;

    @Column(nullable = false, length = 500)
    private String description = "";

    @Column(name = "uom_id", nullable = false)
    private long uomId;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "unit_price", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "need_by_date")
    private LocalDate needByDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "destination_type", nullable = false, length = 20)
    private DestinationType destinationType = DestinationType.Inventory;

    @Column(name = "destination_org_id")
    private Long destinationOrgId;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "charge_account_id", nullable = false)
    private long chargeAccountId;

    @Column(name = "suggested_supplier_id")
    private Long suggestedSupplierId;

    @Column(name = "source_org_id")
    private Long sourceOrgId;

    @Column(name = "source_sub_inventory_id")
    private Long sourceSubInventoryId;

    @Column(name = "quantity_ordered", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityOrdered = BigDecimal.ZERO;

    @Column(name = "quantity_received", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityReceived = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequisitionLineStatus status = RequisitionLineStatus.Open;

    public long getRequisitionId() { return requisitionId; }
    public void setRequisitionId(long requisitionId) { this.requisitionId = requisitionId; }
    public int getLineNumber() { return lineNumber; }
    public void setLineNumber(int lineNumber) { this.lineNumber = lineNumber; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public long getUomId() { return uomId; }
    public void setUomId(long uomId) { this.uomId = uomId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public LocalDate getNeedByDate() { return needByDate; }
    public void setNeedByDate(LocalDate needByDate) { this.needByDate = needByDate; }
    public DestinationType getDestinationType() { return destinationType; }
    public void setDestinationType(DestinationType destinationType) { this.destinationType = destinationType; }
    public Long getDestinationOrgId() { return destinationOrgId; }
    public void setDestinationOrgId(Long destinationOrgId) { this.destinationOrgId = destinationOrgId; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public long getChargeAccountId() { return chargeAccountId; }
    public void setChargeAccountId(long chargeAccountId) { this.chargeAccountId = chargeAccountId; }
    public Long getSuggestedSupplierId() { return suggestedSupplierId; }
    public void setSuggestedSupplierId(Long suggestedSupplierId) { this.suggestedSupplierId = suggestedSupplierId; }
    public Long getSourceOrgId() { return sourceOrgId; }
    public void setSourceOrgId(Long sourceOrgId) { this.sourceOrgId = sourceOrgId; }
    public Long getSourceSubInventoryId() { return sourceSubInventoryId; }
    public void setSourceSubInventoryId(Long sourceSubInventoryId) { this.sourceSubInventoryId = sourceSubInventoryId; }
    public BigDecimal getQuantityOrdered() { return quantityOrdered; }
    public void setQuantityOrdered(BigDecimal quantityOrdered) { this.quantityOrdered = quantityOrdered; }
    public BigDecimal getQuantityReceived() { return quantityReceived; }
    public void setQuantityReceived(BigDecimal quantityReceived) { this.quantityReceived = quantityReceived; }
    public RequisitionLineStatus getStatus() { return status; }
    public void setStatus(RequisitionLineStatus status) { this.status = status; }
}
