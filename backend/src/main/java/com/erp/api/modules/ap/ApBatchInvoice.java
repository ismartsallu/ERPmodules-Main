package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "ap_batch_invoices", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ap_batch_inv", columnNames = {"batch_id", "invoice_id"})
})
public class ApBatchInvoice extends AuditableEntity {
    @Column(name = "batch_id", nullable = false)
    private long batchId;

    @Column(name = "invoice_id", nullable = false)
    private long invoiceId;

    public long getBatchId() { return batchId; }
    public void setBatchId(long batchId) { this.batchId = batchId; }
    public long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(long invoiceId) { this.invoiceId = invoiceId; }
}
