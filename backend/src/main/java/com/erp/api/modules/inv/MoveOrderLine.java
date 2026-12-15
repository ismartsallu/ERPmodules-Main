package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "inv_move_order_lines", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_mo_line_num", columnNames = {"move_order_id", "line_number"})
})
public class MoveOrderLine extends AuditableEntity {
    @Column(name = "move_order_id", nullable = false)
    private long moveOrderId;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "uom_id")
    private Long uomId;

    @Column(name = "from_sub_inventory_id")
    private Long fromSubInventoryId;

    @Column(name = "to_sub_inventory_id")
    private Long toSubInventoryId;

    @Column(name = "to_locator_id")
    private Long toLocatorId;

    @Column(name = "to_account_id")
    private Long toAccountId;

    @Column(name = "reason_id")
    private Long reasonId;

    @Column(name = "quantity_allocated", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityAllocated = BigDecimal.ZERO;

    @Column(name = "quantity_transacted", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityTransacted = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MoveOrderLineStatus status = MoveOrderLineStatus.Open;

    public long getMoveOrderId() { return moveOrderId; }
    public void setMoveOrderId(long moveOrderId) { this.moveOrderId = moveOrderId; }
    public int getLineNumber() { return lineNumber; }
    public void setLineNumber(int lineNumber) { this.lineNumber = lineNumber; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public Long getUomId() { return uomId; }
    public void setUomId(Long uomId) { this.uomId = uomId; }
    public Long getFromSubInventoryId() { return fromSubInventoryId; }
    public void setFromSubInventoryId(Long fromSubInventoryId) { this.fromSubInventoryId = fromSubInventoryId; }
    public Long getToSubInventoryId() { return toSubInventoryId; }
    public void setToSubInventoryId(Long toSubInventoryId) { this.toSubInventoryId = toSubInventoryId; }
    public Long getToLocatorId() { return toLocatorId; }
    public void setToLocatorId(Long toLocatorId) { this.toLocatorId = toLocatorId; }
    public Long getToAccountId() { return toAccountId; }
    public void setToAccountId(Long toAccountId) { this.toAccountId = toAccountId; }
    public Long getReasonId() { return reasonId; }
    public void setReasonId(Long reasonId) { this.reasonId = reasonId; }
    public BigDecimal getQuantityAllocated() { return quantityAllocated; }
    public void setQuantityAllocated(BigDecimal quantityAllocated) { this.quantityAllocated = quantityAllocated; }
    public BigDecimal getQuantityTransacted() { return quantityTransacted; }
    public void setQuantityTransacted(BigDecimal quantityTransacted) { this.quantityTransacted = quantityTransacted; }
    public MoveOrderLineStatus getStatus() { return status; }
    public void setStatus(MoveOrderLineStatus status) { this.status = status; }
}
