package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "ap_batch_exclusions", indexes = {
        @Index(name = "ix_ap_batch_excl_batch", columnList = "batch_id")
})
public class ApBatchExclusion extends AuditableEntity {
    @Column(name = "batch_id", nullable = false)
    private long batchId;

    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(name = "supplier_site_id")
    private Long supplierSiteId;

    @Column(nullable = false, length = 400)
    private String reason = "";

    public long getBatchId() { return batchId; }
    public void setBatchId(long batchId) { this.batchId = batchId; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public Long getSupplierSiteId() { return supplierSiteId; }
    public void setSupplierSiteId(Long supplierSiteId) { this.supplierSiteId = supplierSiteId; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
