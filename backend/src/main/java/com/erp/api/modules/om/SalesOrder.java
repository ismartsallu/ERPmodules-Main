package com.erp.api.modules.om;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "om_sales_orders", uniqueConstraints = {
        @UniqueConstraint(name = "uk_om_sales_orders_number", columnNames = "number")
}, indexes = {
        @Index(name = "ix_om_orders_cust", columnList = "customer_id"),
        @Index(name = "ix_om_orders_status", columnList = "status"),
        @Index(name = "ix_om_orders_ou", columnList = "operating_unit_id")
})
public class SalesOrder extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "order_type_id", nullable = false)
    private long orderTypeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderCategory category = OrderCategory.Order;

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "customer_id", nullable = false)
    private long customerId;

    @Column(name = "bill_to_site_id", nullable = false)
    private long billToSiteId;

    @Column(name = "ship_to_site_id", nullable = false)
    private long shipToSiteId;

    @Column(name = "warehouse_id", nullable = false)
    private long warehouseId;

    @Column(name = "price_list_id")
    private Long priceListId;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    @Column(name = "payment_term_id")
    private Long paymentTermId;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "request_date")
    private LocalDate requestDate;

    @Column(name = "quote_expiry_date")
    private LocalDate quoteExpiryDate;

    @Column(name = "quote_id")
    private Long quoteId;

    @Column(name = "return_of_order_id")
    private Long returnOfOrderId;

    @Column(name = "customer_po", length = 80)
    private String customerPo;

    @Column(length = 120)
    private String salesperson;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "tax_total", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxTotal = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SalesOrderStatus status = SalesOrderStatus.Draft;

    @Column(name = "on_hold", nullable = false)
    private boolean onHold;

    @Column(name = "booked_at")
    private Instant bookedAt;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOrderTypeId() { return orderTypeId; }
    public void setOrderTypeId(long orderTypeId) { this.orderTypeId = orderTypeId; }
    public OrderCategory getCategory() { return category; }
    public void setCategory(OrderCategory category) { this.category = category; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getCustomerId() { return customerId; }
    public void setCustomerId(long customerId) { this.customerId = customerId; }
    public long getBillToSiteId() { return billToSiteId; }
    public void setBillToSiteId(long billToSiteId) { this.billToSiteId = billToSiteId; }
    public long getShipToSiteId() { return shipToSiteId; }
    public void setShipToSiteId(long shipToSiteId) { this.shipToSiteId = shipToSiteId; }
    public long getWarehouseId() { return warehouseId; }
    public void setWarehouseId(long warehouseId) { this.warehouseId = warehouseId; }
    public Long getPriceListId() { return priceListId; }
    public void setPriceListId(Long priceListId) { this.priceListId = priceListId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public Long getPaymentTermId() { return paymentTermId; }
    public void setPaymentTermId(Long paymentTermId) { this.paymentTermId = paymentTermId; }
    public LocalDate getOrderDate() { return orderDate; }
    public void setOrderDate(LocalDate orderDate) { this.orderDate = orderDate; }
    public LocalDate getRequestDate() { return requestDate; }
    public void setRequestDate(LocalDate requestDate) { this.requestDate = requestDate; }
    public LocalDate getQuoteExpiryDate() { return quoteExpiryDate; }
    public void setQuoteExpiryDate(LocalDate quoteExpiryDate) { this.quoteExpiryDate = quoteExpiryDate; }
    public Long getQuoteId() { return quoteId; }
    public void setQuoteId(Long quoteId) { this.quoteId = quoteId; }
    public Long getReturnOfOrderId() { return returnOfOrderId; }
    public void setReturnOfOrderId(Long returnOfOrderId) { this.returnOfOrderId = returnOfOrderId; }
    public String getCustomerPo() { return customerPo; }
    public void setCustomerPo(String customerPo) { this.customerPo = customerPo; }
    public String getSalesperson() { return salesperson; }
    public void setSalesperson(String salesperson) { this.salesperson = salesperson; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getTaxTotal() { return taxTotal; }
    public void setTaxTotal(BigDecimal taxTotal) { this.taxTotal = taxTotal; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public SalesOrderStatus getStatus() { return status; }
    public void setStatus(SalesOrderStatus status) { this.status = status; }
    public boolean isOnHold() { return onHold; }
    public void setOnHold(boolean onHold) { this.onHold = onHold; }
    public Instant getBookedAt() { return bookedAt; }
    public void setBookedAt(Instant bookedAt) { this.bookedAt = bookedAt; }
}
