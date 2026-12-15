package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "inv_uom_conversions", indexes = {
        @Index(name = "ix_inv_uom_conv_tuple", columnList = "item_id, from_uom_id, to_uom_id")
})
public class UomConversion extends AuditableEntity {
    @Column(name = "item_id")
    private Long itemId;

    @Column(name = "from_uom_id", nullable = false)
    private long fromUomId;

    @Column(name = "to_uom_id", nullable = false)
    private long toUomId;

    @Column(nullable = false, precision = 28, scale = 10)
    private BigDecimal rate = BigDecimal.ONE;

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public long getFromUomId() { return fromUomId; }
    public void setFromUomId(long fromUomId) { this.fromUomId = fromUomId; }
    public long getToUomId() { return toUomId; }
    public void setToUomId(long toUomId) { this.toUomId = toUomId; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
}
