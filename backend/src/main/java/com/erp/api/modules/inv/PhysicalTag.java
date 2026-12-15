package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "inv_physical_tags", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_phys_tag_num", columnNames = {"physical_inventory_id", "tag_number"})
}, indexes = {
        @Index(name = "ix_inv_phys_tag_item", columnList = "physical_inventory_id, item_id")
})
public class PhysicalTag extends AuditableEntity {
    @Column(name = "physical_inventory_id", nullable = false)
    private long physicalInventoryId;

    @Column(name = "tag_number", nullable = false, length = 30)
    private String tagNumber = "";

    @Column(name = "is_blank", nullable = false)
    @JsonProperty("isBlank")
    private boolean isBlank;

    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "sub_inventory_id", nullable = false)
    private long subInventoryId;

    @Column(name = "locator_id")
    private Long locatorId;

    @Column(name = "lot_number", nullable = false, length = 80)
    private String lotNumber = "";

    @Column(name = "serial_number", length = 80)
    private String serialNumber;

    @Column(name = "system_quantity", nullable = false, precision = 18, scale = 6)
    private BigDecimal systemQuantity = BigDecimal.ZERO;

    @Column(name = "unit_cost", nullable = false, precision = 18, scale = 6)
    private BigDecimal unitCost = BigDecimal.ZERO;

    @Column(name = "count_quantity", precision = 18, scale = 6)
    private BigDecimal countQuantity;

    @Column(name = "count_entered_quantity", precision = 18, scale = 6)
    private BigDecimal countEnteredQuantity;

    @Column(name = "count_uom_id")
    private Long countUomId;

    @Column(name = "counted_by")
    private Long countedBy;

    @Column(name = "counted_at")
    private Instant countedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PhysicalTagStatus status = PhysicalTagStatus.Pending;

    @Enumerated(EnumType.STRING)
    @Column(name = "adjustment_type", nullable = false, length = 20)
    private PhysicalAdjustmentType adjustmentType = PhysicalAdjustmentType.None;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 20)
    private PhysicalApprovalStatus approvalStatus = PhysicalApprovalStatus.NotRequired;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approval_comment", length = 500)
    private String approvalComment;

    @Column(name = "adjustment_transaction_id")
    private Long adjustmentTransactionId;

    public long getPhysicalInventoryId() { return physicalInventoryId; }
    public void setPhysicalInventoryId(long physicalInventoryId) { this.physicalInventoryId = physicalInventoryId; }
    public String getTagNumber() { return tagNumber; }
    public void setTagNumber(String tagNumber) { this.tagNumber = tagNumber; }
    @JsonProperty("isBlank")
    public boolean isBlank() { return isBlank; }
    public void setBlank(boolean blank) { isBlank = blank; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(long subInventoryId) { this.subInventoryId = subInventoryId; }
    public Long getLocatorId() { return locatorId; }
    public void setLocatorId(Long locatorId) { this.locatorId = locatorId; }
    public String getLotNumber() { return lotNumber; }
    public void setLotNumber(String lotNumber) { this.lotNumber = lotNumber; }
    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }
    public BigDecimal getSystemQuantity() { return systemQuantity; }
    public void setSystemQuantity(BigDecimal systemQuantity) { this.systemQuantity = systemQuantity; }
    public BigDecimal getUnitCost() { return unitCost; }
    public void setUnitCost(BigDecimal unitCost) { this.unitCost = unitCost; }
    public BigDecimal getCountQuantity() { return countQuantity; }
    public void setCountQuantity(BigDecimal countQuantity) { this.countQuantity = countQuantity; }
    public BigDecimal getCountEnteredQuantity() { return countEnteredQuantity; }
    public void setCountEnteredQuantity(BigDecimal countEnteredQuantity) { this.countEnteredQuantity = countEnteredQuantity; }
    public Long getCountUomId() { return countUomId; }
    public void setCountUomId(Long countUomId) { this.countUomId = countUomId; }
    public Long getCountedBy() { return countedBy; }
    public void setCountedBy(Long countedBy) { this.countedBy = countedBy; }
    public Instant getCountedAt() { return countedAt; }
    public void setCountedAt(Instant countedAt) { this.countedAt = countedAt; }
    public PhysicalTagStatus getStatus() { return status; }
    public void setStatus(PhysicalTagStatus status) { this.status = status; }
    public PhysicalAdjustmentType getAdjustmentType() { return adjustmentType; }
    public void setAdjustmentType(PhysicalAdjustmentType adjustmentType) { this.adjustmentType = adjustmentType; }
    public PhysicalApprovalStatus getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(PhysicalApprovalStatus approvalStatus) { this.approvalStatus = approvalStatus; }
    public Long getApprovedBy() { return approvedBy; }
    public void setApprovedBy(Long approvedBy) { this.approvedBy = approvedBy; }
    public String getApprovalComment() { return approvalComment; }
    public void setApprovalComment(String approvalComment) { this.approvalComment = approvalComment; }
    public Long getAdjustmentTransactionId() { return adjustmentTransactionId; }
    public void setAdjustmentTransactionId(Long adjustmentTransactionId) { this.adjustmentTransactionId = adjustmentTransactionId; }
}
