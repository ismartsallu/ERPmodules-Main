package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_item_statuses", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_item_statuses_code", columnNames = "code")
})
public class ItemStatus extends AuditableEntity {
    @Column(nullable = false, length = 20)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(nullable = false)
    private boolean purchasable = true;

    @Column(nullable = false)
    private boolean stockable = true;

    @Column(nullable = false)
    private boolean transactable = true;

    @Column(name = "customer_orderable", nullable = false)
    private boolean customerOrderable = true;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public boolean isPurchasable() { return purchasable; }
    public void setPurchasable(boolean purchasable) { this.purchasable = purchasable; }
    public boolean isStockable() { return stockable; }
    public void setStockable(boolean stockable) { this.stockable = stockable; }
    public boolean isTransactable() { return transactable; }
    public void setTransactable(boolean transactable) { this.transactable = transactable; }
    public boolean isCustomerOrderable() { return customerOrderable; }
    public void setCustomerOrderable(boolean customerOrderable) { this.customerOrderable = customerOrderable; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
