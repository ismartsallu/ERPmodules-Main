package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "inv_item_orgs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_item_orgs_item_org", columnNames = {"item_id", "org_id"})
})
public class ItemOrg extends AuditableEntity {
    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(name = "status_code", length = 20)
    private String statusCode;

    @Column(name = "lot_controlled", nullable = false)
    private boolean lotControlled;

    @Enumerated(EnumType.STRING)
    @Column(name = "serial_control", nullable = false, length = 20)
    private SerialControl serialControl = SerialControl.None;

    @Column(name = "shelf_life_days")
    private Integer shelfLifeDays;

    @Column(name = "min_qty", precision = 18, scale = 4)
    private BigDecimal minQty;

    @Column(name = "max_qty", precision = 18, scale = 4)
    private BigDecimal maxQty;

    @Column(name = "reorder_qty", precision = 18, scale = 4)
    private BigDecimal reorderQty;

    @Column(precision = 18, scale = 4)
    private BigDecimal eoq;

    @Column(name = "fixed_lot_multiple", precision = 18, scale = 4)
    private BigDecimal fixedLotMultiple;

    @Column(name = "min_order_qty", precision = 18, scale = 4)
    private BigDecimal minOrderQty;

    @Column(name = "max_order_qty", precision = 18, scale = 4)
    private BigDecimal maxOrderQty;

    @Column(name = "default_sub_inventory_id")
    private Long defaultSubInventoryId;

    @Column(name = "default_locator_id")
    private Long defaultLocatorId;

    @Column(name = "last_receipt_date")
    private LocalDate lastReceiptDate;

    @Column(name = "last_receipt_qty", precision = 18, scale = 4)
    private BigDecimal lastReceiptQty;

    @Column(name = "last_grn_number", length = 30)
    private String lastGrnNumber;

    @Column(name = "last_mrn_number", length = 30)
    private String lastMrnNumber;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public String getStatusCode() { return statusCode; }
    public void setStatusCode(String statusCode) { this.statusCode = statusCode; }
    public boolean isLotControlled() { return lotControlled; }
    public void setLotControlled(boolean lotControlled) { this.lotControlled = lotControlled; }
    public SerialControl getSerialControl() { return serialControl; }
    public void setSerialControl(SerialControl serialControl) { this.serialControl = serialControl; }
    public Integer getShelfLifeDays() { return shelfLifeDays; }
    public void setShelfLifeDays(Integer shelfLifeDays) { this.shelfLifeDays = shelfLifeDays; }
    public BigDecimal getMinQty() { return minQty; }
    public void setMinQty(BigDecimal minQty) { this.minQty = minQty; }
    public BigDecimal getMaxQty() { return maxQty; }
    public void setMaxQty(BigDecimal maxQty) { this.maxQty = maxQty; }
    public BigDecimal getReorderQty() { return reorderQty; }
    public void setReorderQty(BigDecimal reorderQty) { this.reorderQty = reorderQty; }
    public BigDecimal getEoq() { return eoq; }
    public void setEoq(BigDecimal eoq) { this.eoq = eoq; }
    public BigDecimal getFixedLotMultiple() { return fixedLotMultiple; }
    public void setFixedLotMultiple(BigDecimal fixedLotMultiple) { this.fixedLotMultiple = fixedLotMultiple; }
    public BigDecimal getMinOrderQty() { return minOrderQty; }
    public void setMinOrderQty(BigDecimal minOrderQty) { this.minOrderQty = minOrderQty; }
    public BigDecimal getMaxOrderQty() { return maxOrderQty; }
    public void setMaxOrderQty(BigDecimal maxOrderQty) { this.maxOrderQty = maxOrderQty; }
    public Long getDefaultSubInventoryId() { return defaultSubInventoryId; }
    public void setDefaultSubInventoryId(Long defaultSubInventoryId) { this.defaultSubInventoryId = defaultSubInventoryId; }
    public Long getDefaultLocatorId() { return defaultLocatorId; }
    public void setDefaultLocatorId(Long defaultLocatorId) { this.defaultLocatorId = defaultLocatorId; }
    public LocalDate getLastReceiptDate() { return lastReceiptDate; }
    public void setLastReceiptDate(LocalDate lastReceiptDate) { this.lastReceiptDate = lastReceiptDate; }
    public BigDecimal getLastReceiptQty() { return lastReceiptQty; }
    public void setLastReceiptQty(BigDecimal lastReceiptQty) { this.lastReceiptQty = lastReceiptQty; }
    public String getLastGrnNumber() { return lastGrnNumber; }
    public void setLastGrnNumber(String lastGrnNumber) { this.lastGrnNumber = lastGrnNumber; }
    public String getLastMrnNumber() { return lastMrnNumber; }
    public void setLastMrnNumber(String lastMrnNumber) { this.lastMrnNumber = lastMrnNumber; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
