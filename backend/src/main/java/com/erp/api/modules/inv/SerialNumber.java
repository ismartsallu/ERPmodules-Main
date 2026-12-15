package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_serial_numbers", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_serials_item_serial", columnNames = {"item_id", "serial_no"})
})
public class SerialNumber extends AuditableEntity {
    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "serial_no", nullable = false, length = 80)
    private String serial = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SerialStatus status = SerialStatus.InStock;

    @Column(name = "org_id")
    private Long orgId;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "locator_id")
    private Long locatorId;

    @Column(name = "lot_number", length = 80)
    private String lotNumber;

    @Column(name = "last_transaction_id")
    private Long lastTransactionId;

    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public String getSerial() { return serial; }
    public void setSerial(String serial) { this.serial = serial; }
    public SerialStatus getStatus() { return status; }
    public void setStatus(SerialStatus status) { this.status = status; }
    public Long getOrgId() { return orgId; }
    public void setOrgId(Long orgId) { this.orgId = orgId; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public Long getLocatorId() { return locatorId; }
    public void setLocatorId(Long locatorId) { this.locatorId = locatorId; }
    public String getLotNumber() { return lotNumber; }
    public void setLotNumber(String lotNumber) { this.lotNumber = lotNumber; }
    public Long getLastTransactionId() { return lastTransactionId; }
    public void setLastTransactionId(Long lastTransactionId) { this.lastTransactionId = lastTransactionId; }
}
