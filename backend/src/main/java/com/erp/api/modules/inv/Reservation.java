package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "inv_reservations", indexes = {
        @Index(name = "ix_inv_res_org_item_status", columnList = "org_id, item_id, status"),
        @Index(name = "ix_inv_res_demand", columnList = "demand_source_type, demand_source_id")
})
public class Reservation extends AuditableEntity {
    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "locator_id")
    private Long locatorId;

    @Column(name = "lot_number", length = 80)
    private String lotNumber;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "demand_source_type", nullable = false, length = 20)
    private String demandSourceType = "MANUAL";

    @Column(name = "demand_source_id", nullable = false)
    private long demandSourceId;

    @Column(name = "demand_source_line_id")
    private Long demandSourceLineId;

    @Column(name = "need_by_date")
    private LocalDate needByDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status = ReservationStatus.Open;

    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public Long getLocatorId() { return locatorId; }
    public void setLocatorId(Long locatorId) { this.locatorId = locatorId; }
    public String getLotNumber() { return lotNumber; }
    public void setLotNumber(String lotNumber) { this.lotNumber = lotNumber; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public String getDemandSourceType() { return demandSourceType; }
    public void setDemandSourceType(String demandSourceType) { this.demandSourceType = demandSourceType; }
    public long getDemandSourceId() { return demandSourceId; }
    public void setDemandSourceId(long demandSourceId) { this.demandSourceId = demandSourceId; }
    public Long getDemandSourceLineId() { return demandSourceLineId; }
    public void setDemandSourceLineId(Long demandSourceLineId) { this.demandSourceLineId = demandSourceLineId; }
    public LocalDate getNeedByDate() { return needByDate; }
    public void setNeedByDate(LocalDate needByDate) { this.needByDate = needByDate; }
    public ReservationStatus getStatus() { return status; }
    public void setStatus(ReservationStatus status) { this.status = status; }
}
