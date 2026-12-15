package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.erp.api.shared.StringListConverter;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.List;

@Entity
@Table(name = "inv_move_order_allocations", indexes = {
        @Index(name = "ix_inv_mo_alloc_line", columnList = "line_id")
})
public class MoveOrderAllocation extends AuditableEntity {
    @Column(name = "line_id", nullable = false)
    private long lineId;

    @Column(name = "sub_inventory_id", nullable = false)
    private long subInventoryId;

    @Column(name = "locator_id")
    private Long locatorId;

    @Column(name = "lot_number", length = 80)
    private String lotNumber;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "quantity_transacted", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityTransacted = BigDecimal.ZERO;

    @Column(name = "reservation_id", nullable = false)
    private long reservationId;

    @Convert(converter = StringListConverter.class)
    @Column(columnDefinition = "TEXT")
    private List<String> serials;

    public long getLineId() { return lineId; }
    public void setLineId(long lineId) { this.lineId = lineId; }
    public long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(long subInventoryId) { this.subInventoryId = subInventoryId; }
    public Long getLocatorId() { return locatorId; }
    public void setLocatorId(Long locatorId) { this.locatorId = locatorId; }
    public String getLotNumber() { return lotNumber; }
    public void setLotNumber(String lotNumber) { this.lotNumber = lotNumber; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getQuantityTransacted() { return quantityTransacted; }
    public void setQuantityTransacted(BigDecimal quantityTransacted) { this.quantityTransacted = quantityTransacted; }
    public long getReservationId() { return reservationId; }
    public void setReservationId(long reservationId) { this.reservationId = reservationId; }
    public List<String> getSerials() { return serials; }
    public void setSerials(List<String> serials) { this.serials = serials; }
}
