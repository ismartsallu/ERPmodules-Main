package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "inv_minmax_run_lines", indexes = {
        @Index(name = "ix_inv_minmax_line_run", columnList = "run_id")
})
public class MinMaxRunLine extends AuditableEntity {
    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(name = "item_id", nullable = false)
    private long itemId;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "on_hand", nullable = false, precision = 18, scale = 6)
    private BigDecimal onHand = BigDecimal.ZERO;

    @Column(name = "on_order", nullable = false, precision = 18, scale = 6)
    private BigDecimal onOrder = BigDecimal.ZERO;

    @Column(name = "open_demand", nullable = false, precision = 18, scale = 6)
    private BigDecimal openDemand = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal available = BigDecimal.ZERO;

    @Column(name = "min_qty", nullable = false, precision = 18, scale = 6)
    private BigDecimal minQty = BigDecimal.ZERO;

    @Column(name = "max_qty", nullable = false, precision = 18, scale = 6)
    private BigDecimal maxQty = BigDecimal.ZERO;

    @Column(name = "order_qty", nullable = false, precision = 18, scale = 6)
    private BigDecimal orderQty = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", length = 20)
    private ReplenishmentSourceType sourceType;

    @Column(name = "source_org_id")
    private Long sourceOrgId;

    @Column(name = "source_sub_inventory_id")
    private Long sourceSubInventoryId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private MinMaxResult result = MinMaxResult.None;

    @Column(name = "result_document_id")
    private Long resultDocumentId;

    @Column(length = 500)
    private String message;

    public long getRunId() { return runId; }
    public void setRunId(long runId) { this.runId = runId; }
    public long getItemId() { return itemId; }
    public void setItemId(long itemId) { this.itemId = itemId; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public BigDecimal getOnHand() { return onHand; }
    public void setOnHand(BigDecimal onHand) { this.onHand = onHand; }
    public BigDecimal getOnOrder() { return onOrder; }
    public void setOnOrder(BigDecimal onOrder) { this.onOrder = onOrder; }
    public BigDecimal getOpenDemand() { return openDemand; }
    public void setOpenDemand(BigDecimal openDemand) { this.openDemand = openDemand; }
    public BigDecimal getAvailable() { return available; }
    public void setAvailable(BigDecimal available) { this.available = available; }
    public BigDecimal getMinQty() { return minQty; }
    public void setMinQty(BigDecimal minQty) { this.minQty = minQty; }
    public BigDecimal getMaxQty() { return maxQty; }
    public void setMaxQty(BigDecimal maxQty) { this.maxQty = maxQty; }
    public BigDecimal getOrderQty() { return orderQty; }
    public void setOrderQty(BigDecimal orderQty) { this.orderQty = orderQty; }
    public ReplenishmentSourceType getSourceType() { return sourceType; }
    public void setSourceType(ReplenishmentSourceType sourceType) { this.sourceType = sourceType; }
    public Long getSourceOrgId() { return sourceOrgId; }
    public void setSourceOrgId(Long sourceOrgId) { this.sourceOrgId = sourceOrgId; }
    public Long getSourceSubInventoryId() { return sourceSubInventoryId; }
    public void setSourceSubInventoryId(Long sourceSubInventoryId) { this.sourceSubInventoryId = sourceSubInventoryId; }
    public MinMaxResult getResult() { return result; }
    public void setResult(MinMaxResult result) { this.result = result; }
    public Long getResultDocumentId() { return resultDocumentId; }
    public void setResultDocumentId(Long resultDocumentId) { this.resultDocumentId = resultDocumentId; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
