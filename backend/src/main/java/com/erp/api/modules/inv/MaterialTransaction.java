package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "inv_material_transactions", indexes = {
        @Index(name = "ix_inv_mat_txn_org_item_date", columnList = "org_id, item_id, transaction_date"),
        @Index(name = "ix_inv_mat_txn_src", columnList = "source_type, source_id"),
        @Index(name = "ix_inv_mat_txn_shp", columnList = "shipment_number")
})
public class MaterialTransaction extends AuditableEntity {
    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "transaction_type_id", nullable = false)
    private long transactionTypeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TxnAction action = TxnAction.Receipt;

    @Column(name = "transaction_date", nullable = false)
    private LocalDate transactionDate;

    @Column(name = "inv_period_id", nullable = false)
    private long invPeriodId;

    @Column(name = "sub_inventory_id", nullable = false)
    private long subInventoryId;

    @Column(name = "locator_id")
    private Long locatorId;

    @Column(name = "lot_number", length = 80)
    private String lotNumber;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "transaction_uom_id", nullable = false)
    private long transactionUomId;

    @Column(name = "transaction_quantity", nullable = false, precision = 18, scale = 4)
    private BigDecimal transactionQuantity = BigDecimal.ZERO;

    @Column(name = "unit_cost", nullable = false, precision = 18, scale = 6)
    private BigDecimal unitCost = BigDecimal.ZERO;

    @Column(name = "new_average_cost", nullable = false, precision = 18, scale = 6)
    private BigDecimal newAverageCost = BigDecimal.ZERO;

    @Column(name = "transfer_org_id")
    private Long transferOrgId;

    @Column(name = "transfer_sub_inventory_id")
    private Long transferSubInventoryId;

    @Column(name = "transfer_locator_id")
    private Long transferLocatorId;

    @Column(name = "transfer_transaction_id")
    private Long transferTransactionId;

    @Column(name = "shipment_number", length = 30)
    private String shipmentNumber;

    @Column(name = "source_type", nullable = false, length = 20)
    private String sourceType = "INVENTORY";

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "source_line_id")
    private Long sourceLineId;

    @Column(name = "reason_id")
    private Long reasonId;

    @Column(name = "distribution_account_id")
    private Long distributionAccountId;

    @Column(length = 240)
    private String reference;

    @Column(name = "gl_journal_id")
    private Long glJournalId;

    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public long getTransactionTypeId() { return transactionTypeId; }
    public void setTransactionTypeId(long transactionTypeId) { this.transactionTypeId = transactionTypeId; }
    public TxnAction getAction() { return action; }
    public void setAction(TxnAction action) { this.action = action; }
    public LocalDate getTransactionDate() { return transactionDate; }
    public void setTransactionDate(LocalDate transactionDate) { this.transactionDate = transactionDate; }
    public long getInvPeriodId() { return invPeriodId; }
    public void setInvPeriodId(long invPeriodId) { this.invPeriodId = invPeriodId; }
    public long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(long subInventoryId) { this.subInventoryId = subInventoryId; }
    public Long getLocatorId() { return locatorId; }
    public void setLocatorId(Long locatorId) { this.locatorId = locatorId; }
    public String getLotNumber() { return lotNumber; }
    public void setLotNumber(String lotNumber) { this.lotNumber = lotNumber; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public long getTransactionUomId() { return transactionUomId; }
    public void setTransactionUomId(long transactionUomId) { this.transactionUomId = transactionUomId; }
    public BigDecimal getTransactionQuantity() { return transactionQuantity; }
    public void setTransactionQuantity(BigDecimal transactionQuantity) { this.transactionQuantity = transactionQuantity; }
    public BigDecimal getUnitCost() { return unitCost; }
    public void setUnitCost(BigDecimal unitCost) { this.unitCost = unitCost; }
    public BigDecimal getNewAverageCost() { return newAverageCost; }
    public void setNewAverageCost(BigDecimal newAverageCost) { this.newAverageCost = newAverageCost; }
    public Long getTransferOrgId() { return transferOrgId; }
    public void setTransferOrgId(Long transferOrgId) { this.transferOrgId = transferOrgId; }
    public Long getTransferSubInventoryId() { return transferSubInventoryId; }
    public void setTransferSubInventoryId(Long transferSubInventoryId) { this.transferSubInventoryId = transferSubInventoryId; }
    public Long getTransferLocatorId() { return transferLocatorId; }
    public void setTransferLocatorId(Long transferLocatorId) { this.transferLocatorId = transferLocatorId; }
    public Long getTransferTransactionId() { return transferTransactionId; }
    public void setTransferTransactionId(Long transferTransactionId) { this.transferTransactionId = transferTransactionId; }
    public String getShipmentNumber() { return shipmentNumber; }
    public void setShipmentNumber(String shipmentNumber) { this.shipmentNumber = shipmentNumber; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public Long getSourceId() { return sourceId; }
    public void setSourceId(Long sourceId) { this.sourceId = sourceId; }
    public Long getSourceLineId() { return sourceLineId; }
    public void setSourceLineId(Long sourceLineId) { this.sourceLineId = sourceLineId; }
    public Long getReasonId() { return reasonId; }
    public void setReasonId(Long reasonId) { this.reasonId = reasonId; }
    public Long getDistributionAccountId() { return distributionAccountId; }
    public void setDistributionAccountId(Long distributionAccountId) { this.distributionAccountId = distributionAccountId; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public Long getGlJournalId() { return glJournalId; }
    public void setGlJournalId(Long glJournalId) { this.glJournalId = glJournalId; }
}
