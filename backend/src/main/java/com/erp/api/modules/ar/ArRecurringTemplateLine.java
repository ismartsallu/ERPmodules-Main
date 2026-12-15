package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ar_recurring_template_lines", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_rec_tpl_ln_num", columnNames = {"template_id", "line_number"})
})
public class ArRecurringTemplateLine extends AuditableEntity {
    @Column(name = "template_id", nullable = false)
    private long templateId;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ArLineType type = ArLineType.Item;

    @Column(name = "item_id")
    private Long itemId;

    @Column(nullable = false, length = 500)
    private String description = "";

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ONE;

    @Column(name = "unit_price", nullable = false, precision = 18, scale = 6)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "tax_code", length = 30)
    private String taxCode;

    @Column(name = "revenue_account_id")
    private Long revenueAccountId;

    public long getTemplateId() { return templateId; }
    public void setTemplateId(long templateId) { this.templateId = templateId; }
    public int getLineNumber() { return lineNumber; }
    public void setLineNumber(int lineNumber) { this.lineNumber = lineNumber; }
    public ArLineType getType() { return type; }
    public void setType(ArLineType type) { this.type = type; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public String getTaxCode() { return taxCode; }
    public void setTaxCode(String taxCode) { this.taxCode = taxCode; }
    public Long getRevenueAccountId() { return revenueAccountId; }
    public void setRevenueAccountId(Long revenueAccountId) { this.revenueAccountId = revenueAccountId; }
}
