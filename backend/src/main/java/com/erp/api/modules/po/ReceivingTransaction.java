package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "po_receiving_transactions", indexes = {
        @Index(name = "ix_po_recv_receipt", columnList = "receipt_id"),
        @Index(name = "ix_po_recv_po_line", columnList = "po_line_id"),
        @Index(name = "ix_po_recv_parent", columnList = "parent_id")
})
public class ReceivingTransaction extends AuditableEntity {
    @Column(name = "receipt_id", nullable = false)
    private long receiptId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReceivingTxnType type = ReceivingTxnType.Receive;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "po_line_id", nullable = false)
    private long poLineId;

    @Column(name = "po_distribution_id")
    private Long poDistributionId;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "transaction_date", nullable = false)
    private LocalDate transactionDate;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "locator_id")
    private Long locatorId;

    @Column(name = "lots_json", columnDefinition = "TEXT")
    private String lotsJson;

    @Column(name = "serials_json", columnDefinition = "TEXT")
    private String serialsJson;

    @Column(name = "reason_id")
    private Long reasonId;

    @Column(length = 500)
    private String comments;

    @Column(name = "material_transaction_id")
    private Long materialTransactionId;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    public long getReceiptId() { return receiptId; }
    public void setReceiptId(long receiptId) { this.receiptId = receiptId; }
    public ReceivingTxnType getType() { return type; }
    public void setType(ReceivingTxnType type) { this.type = type; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public long getPoLineId() { return poLineId; }
    public void setPoLineId(long poLineId) { this.poLineId = poLineId; }
    public Long getPoDistributionId() { return poDistributionId; }
    public void setPoDistributionId(Long poDistributionId) { this.poDistributionId = poDistributionId; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public LocalDate getTransactionDate() { return transactionDate; }
    public void setTransactionDate(LocalDate transactionDate) { this.transactionDate = transactionDate; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public Long getLocatorId() { return locatorId; }
    public void setLocatorId(Long locatorId) { this.locatorId = locatorId; }
    public String getLotsJson() { return lotsJson; }
    public void setLotsJson(String lotsJson) { this.lotsJson = lotsJson; }
    public String getSerialsJson() { return serialsJson; }
    public void setSerialsJson(String serialsJson) { this.serialsJson = serialsJson; }
    public Long getReasonId() { return reasonId; }
    public void setReasonId(Long reasonId) { this.reasonId = reasonId; }
    public String getComments() { return comments; }
    public void setComments(String comments) { this.comments = comments; }
    public Long getMaterialTransactionId() { return materialTransactionId; }
    public void setMaterialTransactionId(Long materialTransactionId) { this.materialTransactionId = materialTransactionId; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
}
