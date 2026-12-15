package com.erp.api.modules.inv;

import java.io.Serializable;
import java.util.Objects;

public class OnHandBalanceId implements Serializable {
    private long orgId;
    private long itemId;
    private long subInventoryId;
    private long locatorId;
    private String lotNumber = "";

    public OnHandBalanceId() {}
    public OnHandBalanceId(long orgId, long itemId, long subInventoryId, long locatorId, String lotNumber) {
        this.orgId = orgId;
        this.itemId = itemId;
        this.subInventoryId = subInventoryId;
        this.locatorId = locatorId;
        this.lotNumber = lotNumber == null ? "" : lotNumber;
    }

    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(long subInventoryId) { this.subInventoryId = subInventoryId; }
    public long getLocatorId() { return locatorId; }
    public void setLocatorId(long locatorId) { this.locatorId = locatorId; }
    public String getLotNumber() { return lotNumber; }
    public void setLotNumber(String lotNumber) { this.lotNumber = lotNumber; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof OnHandBalanceId that)) return false;
        return orgId == that.orgId && itemId == that.itemId && subInventoryId == that.subInventoryId
                && locatorId == that.locatorId && Objects.equals(lotNumber, that.lotNumber);
    }

    @Override
    public int hashCode() { return Objects.hash(orgId, itemId, subInventoryId, locatorId, lotNumber); }
}
