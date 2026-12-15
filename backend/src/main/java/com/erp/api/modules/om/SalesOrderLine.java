package com.erp.api.modules.om;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "om_sales_order_lines", uniqueConstraints = {
        @UniqueConstraint(name = "uk_om_so_lines_order_num", columnNames = {"sales_order_id", "line_number"})
})
public class SalesOrderLine extends AuditableEntity {
    @Column(name = "sales_order_id", nullable = false)
    private long salesOrderId;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(nullable = false, length = 500)
    private String description = "";

    @Column(name = "uom_id", nullable = false)
    private long uomId;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "list_price", nullable = false, precision = 18, scale = 6)
    private BigDecimal listPrice = BigDecimal.ZERO;

    @Column(name = "discount_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal discountPercent = BigDecimal.ZERO;

    @Column(name = "unit_price", nullable = false, precision = 18, scale = 6)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "tax_code", nullable = false, length = 30)
    private String taxCode = "";

    @Column(name = "tax_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "request_date")
    private LocalDate requestDate;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SalesLineStatus status = SalesLineStatus.Draft;

    @Column(name = "quantity_reserved", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityReserved = BigDecimal.ZERO;

    @Column(name = "quantity_picked", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityPicked = BigDecimal.ZERO;

    @Column(name = "quantity_shipped", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityShipped = BigDecimal.ZERO;

    @Column(name = "quantity_invoiced", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityInvoiced = BigDecimal.ZERO;

    @Column(name = "quantity_cancelled", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityCancelled = BigDecimal.ZERO;

    @Column(name = "quantity_returned", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityReturned = BigDecimal.ZERO;

    @Column(name = "return_of_line_id")
    private Long returnOfLineId;

    @Column(name = "return_reason", length = 500)
    private String returnReason;

    public long getSalesOrderId() { return salesOrderId; }
    public void setSalesOrderId(long salesOrderId) { this.salesOrderId = salesOrderId; }
    public int getLineNumber() { return lineNumber; }
    public void setLineNumber(int lineNumber) { this.lineNumber = lineNumber; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public long getUomId() { return uomId; }
    public void setUomId(long uomId) { this.uomId = uomId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getListPrice() { return listPrice; }
    public void setListPrice(BigDecimal listPrice) { this.listPrice = listPrice; }
    public BigDecimal getDiscountPercent() { return discountPercent; }
    public void setDiscountPercent(BigDecimal discountPercent) { this.discountPercent = discountPercent; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getTaxCode() { return taxCode; }
    public void setTaxCode(String taxCode) { this.taxCode = taxCode; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal taxAmount) { this.taxAmount = taxAmount; }
    public LocalDate getRequestDate() { return requestDate; }
    public void setRequestDate(LocalDate requestDate) { this.requestDate = requestDate; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public SalesLineStatus getStatus() { return status; }
    public void setStatus(SalesLineStatus status) { this.status = status; }
    public BigDecimal getQuantityReserved() { return quantityReserved; }
    public void setQuantityReserved(BigDecimal quantityReserved) { this.quantityReserved = quantityReserved; }
    public BigDecimal getQuantityPicked() { return quantityPicked; }
    public void setQuantityPicked(BigDecimal quantityPicked) { this.quantityPicked = quantityPicked; }
    public BigDecimal getQuantityShipped() { return quantityShipped; }
    public void setQuantityShipped(BigDecimal quantityShipped) { this.quantityShipped = quantityShipped; }
    public BigDecimal getQuantityInvoiced() { return quantityInvoiced; }
    public void setQuantityInvoiced(BigDecimal quantityInvoiced) { this.quantityInvoiced = quantityInvoiced; }
    public BigDecimal getQuantityCancelled() { return quantityCancelled; }
    public void setQuantityCancelled(BigDecimal quantityCancelled) { this.quantityCancelled = quantityCancelled; }
    public BigDecimal getQuantityReturned() { return quantityReturned; }
    public void setQuantityReturned(BigDecimal quantityReturned) { this.quantityReturned = quantityReturned; }
    public Long getReturnOfLineId() { return returnOfLineId; }
    public void setReturnOfLineId(Long returnOfLineId) { this.returnOfLineId = returnOfLineId; }
    public String getReturnReason() { return returnReason; }
    public void setReturnReason(String returnReason) { this.returnReason = returnReason; }
}
