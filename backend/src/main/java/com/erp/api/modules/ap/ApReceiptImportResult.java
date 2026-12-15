package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ap_receipt_import_results", indexes = {
        @Index(name = "ix_ap_ri_res_run", columnList = "run_id")
})
public class ApReceiptImportResult extends AuditableEntity {
    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(name = "supplier_site_id")
    private Long supplierSiteId;

    @Column(nullable = false, length = 1000)
    private String receipts = "";

    @Column(name = "line_count", nullable = false)
    @JsonProperty("lines")
    private int lineCount;

    @Column(nullable = false, length = 3)
    private String currency = "";

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "invoice_id")
    private Long invoiceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReceiptImportResultStatus status = ReceiptImportResultStatus.Draft;

    @Column(length = 1000)
    private String message;

    public long getRunId() { return runId; }
    public void setRunId(long runId) { this.runId = runId; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public Long getSupplierSiteId() { return supplierSiteId; }
    public void setSupplierSiteId(Long supplierSiteId) { this.supplierSiteId = supplierSiteId; }
    public String getReceipts() { return receipts; }
    public void setReceipts(String receipts) { this.receipts = receipts; }
    @JsonProperty("lines")
    public int getLineCount() { return lineCount; }
    public void setLineCount(int lineCount) { this.lineCount = lineCount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public Long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(Long invoiceId) { this.invoiceId = invoiceId; }
    public ReceiptImportResultStatus getStatus() { return status; }
    public void setStatus(ReceiptImportResultStatus status) { this.status = status; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
