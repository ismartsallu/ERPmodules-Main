package com.erp.api.modules.om;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "om_order_types", uniqueConstraints = {
        @UniqueConstraint(name = "uk_om_order_types_code", columnNames = "code")
})
public class OrderType extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 150)
    private String name = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderCategory category = OrderCategory.Order;

    @Column(name = "default_warehouse_id")
    private Long defaultWarehouseId;

    @Column(name = "reserve_on_booking", nullable = false)
    private boolean reserveOnBooking = true;

    @Column(name = "credit_check", nullable = false)
    private boolean creditCheck = true;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public OrderCategory getCategory() { return category; }
    public void setCategory(OrderCategory category) { this.category = category; }
    public Long getDefaultWarehouseId() { return defaultWarehouseId; }
    public void setDefaultWarehouseId(Long defaultWarehouseId) { this.defaultWarehouseId = defaultWarehouseId; }
    public boolean isReserveOnBooking() { return reserveOnBooking; }
    public void setReserveOnBooking(boolean reserveOnBooking) { this.reserveOnBooking = reserveOnBooking; }
    public boolean isCreditCheck() { return creditCheck; }
    public void setCreditCheck(boolean creditCheck) { this.creditCheck = creditCheck; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
