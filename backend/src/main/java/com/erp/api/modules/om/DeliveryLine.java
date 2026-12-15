package com.erp.api.modules.om;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "om_delivery_lines", indexes = {
        @Index(name = "ix_om_deliv_lines_deliv", columnList = "delivery_id"),
        @Index(name = "ix_om_deliv_lines_sol", columnList = "sales_order_line_id")
})
public class DeliveryLine extends AuditableEntity {
    @Column(name = "delivery_id", nullable = false)
    private long deliveryId;

    @Column(name = "sales_order_line_id", nullable = false)
    private long salesOrderLineId;

    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "requested_quantity", nullable = false, precision = 18, scale = 4)
    private BigDecimal requestedQuantity = BigDecimal.ZERO;

    @Column(name = "picked_quantity", nullable = false, precision = 18, scale = 4)
    private BigDecimal pickedQuantity = BigDecimal.ZERO;

    @Column(name = "shipped_quantity", nullable = false, precision = 18, scale = 4)
    private BigDecimal shippedQuantity = BigDecimal.ZERO;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "locator_id")
    private Long locatorId;

    @Column(name = "lot_number", length = 80)
    private String lotNumber;

    @Column(name = "serial_numbers", length = 2000)
    private String serialNumbers;

    @Column(name = "material_transaction_id")
    private Long materialTransactionId;

    public long getDeliveryId() { return deliveryId; }
    public void setDeliveryId(long deliveryId) { this.deliveryId = deliveryId; }
    public long getSalesOrderLineId() { return salesOrderLineId; }
    public void setSalesOrderLineId(long salesOrderLineId) { this.salesOrderLineId = salesOrderLineId; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public BigDecimal getRequestedQuantity() { return requestedQuantity; }
    public void setRequestedQuantity(BigDecimal requestedQuantity) { this.requestedQuantity = requestedQuantity; }
    public BigDecimal getPickedQuantity() { return pickedQuantity; }
    public void setPickedQuantity(BigDecimal pickedQuantity) { this.pickedQuantity = pickedQuantity; }
    public BigDecimal getShippedQuantity() { return shippedQuantity; }
    public void setShippedQuantity(BigDecimal shippedQuantity) { this.shippedQuantity = shippedQuantity; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public Long getLocatorId() { return locatorId; }
    public void setLocatorId(Long locatorId) { this.locatorId = locatorId; }
    public String getLotNumber() { return lotNumber; }
    public void setLotNumber(String lotNumber) { this.lotNumber = lotNumber; }
    public String getSerialNumbers() { return serialNumbers; }
    public void setSerialNumbers(String serialNumbers) { this.serialNumbers = serialNumbers; }
    public Long getMaterialTransactionId() { return materialTransactionId; }
    public void setMaterialTransactionId(Long materialTransactionId) { this.materialTransactionId = materialTransactionId; }
}
