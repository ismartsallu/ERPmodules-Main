package com.erp.api.modules.om;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "om_deliveries", uniqueConstraints = {
        @UniqueConstraint(name = "uk_om_deliveries_number", columnNames = "number")
}, indexes = {
        @Index(name = "ix_om_deliveries_order", columnList = "sales_order_id")
})
public class Delivery extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "sales_order_id", nullable = false)
    private long salesOrderId;

    @Column(name = "warehouse_id", nullable = false)
    private long warehouseId;

    @Column(name = "ship_to_site_id", nullable = false)
    private long shipToSiteId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DeliveryStatus status = DeliveryStatus.PickReleased;

    @Column(name = "move_order_id")
    private Long moveOrderId;

    @Column(name = "ship_date")
    private LocalDate shipDate;

    @Column(length = 100)
    private String carrier;

    @Column(length = 100)
    private String waybill;

    @Column(name = "ar_transaction_id")
    private Long arTransactionId;

    @Column(name = "is_return", nullable = false)
    @JsonProperty("isReturn")
    private boolean isReturn;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getSalesOrderId() { return salesOrderId; }
    public void setSalesOrderId(long salesOrderId) { this.salesOrderId = salesOrderId; }
    public long getWarehouseId() { return warehouseId; }
    public void setWarehouseId(long warehouseId) { this.warehouseId = warehouseId; }
    public long getShipToSiteId() { return shipToSiteId; }
    public void setShipToSiteId(long shipToSiteId) { this.shipToSiteId = shipToSiteId; }
    public DeliveryStatus getStatus() { return status; }
    public void setStatus(DeliveryStatus status) { this.status = status; }
    public Long getMoveOrderId() { return moveOrderId; }
    public void setMoveOrderId(Long moveOrderId) { this.moveOrderId = moveOrderId; }
    public LocalDate getShipDate() { return shipDate; }
    public void setShipDate(LocalDate shipDate) { this.shipDate = shipDate; }
    public String getCarrier() { return carrier; }
    public void setCarrier(String carrier) { this.carrier = carrier; }
    public String getWaybill() { return waybill; }
    public void setWaybill(String waybill) { this.waybill = waybill; }
    public Long getArTransactionId() { return arTransactionId; }
    public void setArTransactionId(Long arTransactionId) { this.arTransactionId = arTransactionId; }
    @JsonProperty("isReturn")
    public boolean isReturn() { return isReturn; }
    public void setReturn(boolean aReturn) { isReturn = aReturn; }
}
