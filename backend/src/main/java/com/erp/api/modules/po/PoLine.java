package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "po_lines", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_lines_po_num", columnNames = {"po_id", "line_number"})
})
public class PoLine extends AuditableEntity {
    @Column(name = "po_id", nullable = false)
    private long poId;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Column(name = "item_id")
    private Long itemId;

    @Column(name = "category_id")
    private Long categoryId;

    @Column(nullable = false, length = 500)
    private String description = "";

    @Column(name = "uom_id", nullable = false)
    private long uomId;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "unit_price", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "tax_code", length = 30)
    private String taxCode;

    @Column(name = "tax_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "need_by_date")
    private LocalDate needByDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReceiptRouting routing = ReceiptRouting.Standard;

    @Column(name = "receipt_tolerance_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal receiptTolerancePercent = BigDecimal.valueOf(5);

    @Enumerated(EnumType.STRING)
    @Column(name = "tolerance_action", nullable = false, length = 20)
    private ToleranceAction toleranceAction = ToleranceAction.Warning;

    @Column(name = "quantity_received", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityReceived = BigDecimal.ZERO;

    @Column(name = "quantity_accepted", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityAccepted = BigDecimal.ZERO;

    @Column(name = "quantity_rejected", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityRejected = BigDecimal.ZERO;

    @Column(name = "quantity_delivered", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityDelivered = BigDecimal.ZERO;

    @Column(name = "quantity_billed", nullable = false, precision = 18, scale = 4)
    private BigDecimal quantityBilled = BigDecimal.ZERO;

    @Column(name = "blanket_line_id")
    private Long blanketLineId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PoLineStatus status = PoLineStatus.Open;

    public long getPoId() { return poId; }
    public void setPoId(long poId) { this.poId = poId; }
    public int getLineNumber() { return lineNumber; }
    public void setLineNumber(int lineNumber) { this.lineNumber = lineNumber; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public long getUomId() { return uomId; }
    public void setUomId(long uomId) { this.uomId = uomId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getTaxCode() { return taxCode; }
    public void setTaxCode(String taxCode) { this.taxCode = taxCode; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal taxAmount) { this.taxAmount = taxAmount; }
    public LocalDate getNeedByDate() { return needByDate; }
    public void setNeedByDate(LocalDate needByDate) { this.needByDate = needByDate; }
    public ReceiptRouting getRouting() { return routing; }
    public void setRouting(ReceiptRouting routing) { this.routing = routing; }
    public BigDecimal getReceiptTolerancePercent() { return receiptTolerancePercent; }
    public void setReceiptTolerancePercent(BigDecimal receiptTolerancePercent) { this.receiptTolerancePercent = receiptTolerancePercent; }
    public ToleranceAction getToleranceAction() { return toleranceAction; }
    public void setToleranceAction(ToleranceAction toleranceAction) { this.toleranceAction = toleranceAction; }
    public BigDecimal getQuantityReceived() { return quantityReceived; }
    public void setQuantityReceived(BigDecimal quantityReceived) { this.quantityReceived = quantityReceived; }
    public BigDecimal getQuantityAccepted() { return quantityAccepted; }
    public void setQuantityAccepted(BigDecimal quantityAccepted) { this.quantityAccepted = quantityAccepted; }
    public BigDecimal getQuantityRejected() { return quantityRejected; }
    public void setQuantityRejected(BigDecimal quantityRejected) { this.quantityRejected = quantityRejected; }
    public BigDecimal getQuantityDelivered() { return quantityDelivered; }
    public void setQuantityDelivered(BigDecimal quantityDelivered) { this.quantityDelivered = quantityDelivered; }
    public BigDecimal getQuantityBilled() { return quantityBilled; }
    public void setQuantityBilled(BigDecimal quantityBilled) { this.quantityBilled = quantityBilled; }
    public Long getBlanketLineId() { return blanketLineId; }
    public void setBlanketLineId(Long blanketLineId) { this.blanketLineId = blanketLineId; }
    public PoLineStatus getStatus() { return status; }
    public void setStatus(PoLineStatus status) { this.status = status; }
}
