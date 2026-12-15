package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "po_rfq_suppliers", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_rfq_sup_rfq_sup", columnNames = {"rfq_id", "supplier_id"})
})
public class RfqSupplier extends AuditableEntity {
    @Column(name = "rfq_id", nullable = false)
    private long rfqId;

    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(name = "site_id", nullable = false)
    private long siteId;

    public long getRfqId() { return rfqId; }
    public void setRfqId(long rfqId) { this.rfqId = rfqId; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public long getSiteId() { return siteId; }
    public void setSiteId(long siteId) { this.siteId = siteId; }
}
