package com.erp.api.modules.om;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "om_price_list_lines", uniqueConstraints = {
        @UniqueConstraint(name = "uk_om_pll_key", columnNames = {"price_list_id", "item_id", "uom_id", "min_quantity", "effective_from"})
})
public class PriceListLine extends AuditableEntity {
    @Column(name = "price_list_id", nullable = false)
    private long priceListId;

    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "uom_id", nullable = false)
    private long uomId;

    @Column(name = "min_quantity", nullable = false, precision = 18, scale = 4)
    private BigDecimal minQuantity = BigDecimal.ZERO;

    @Column(name = "unit_price", nullable = false, precision = 18, scale = 6)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    public long getPriceListId() { return priceListId; }
    public void setPriceListId(long priceListId) { this.priceListId = priceListId; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getUomId() { return uomId; }
    public void setUomId(long uomId) { this.uomId = uomId; }
    public BigDecimal getMinQuantity() { return minQuantity; }
    public void setMinQuantity(BigDecimal minQuantity) { this.minQuantity = minQuantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate effectiveFrom) { this.effectiveFrom = effectiveFrom; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDate effectiveTo) { this.effectiveTo = effectiveTo; }
}
