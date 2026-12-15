package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ap_receipt_import_runs")
public class ApReceiptImportRun extends AuditableEntity {
    @Column(nullable = false, length = 20)
    private String number = "";

    @Column(nullable = false)
    private boolean automatic;

    @Column(name = "operating_unit_id")
    private Long operatingUnitId;

    @Column(name = "supplier_id")
    private Long supplierId;

    @Column(name = "supplier_site_id")
    private Long supplierSiteId;

    @Column(name = "receipt_id")
    private Long receiptId;

    @Column(name = "receipt_from")
    private LocalDate receiptFrom;

    @Column(name = "receipt_to")
    private LocalDate receiptTo;

    @Enumerated(EnumType.STRING)
    @Column(name = "group_by", nullable = false, length = 20)
    private ReceiptImportGrouping groupBy = ReceiptImportGrouping.Receipt;

    @Column(name = "invoice_date")
    private LocalDate invoiceDate;

    @Column(name = "gl_date", nullable = false)
    private LocalDate glDate;

    @Column(name = "validate_flag", nullable = false)
    @JsonProperty("validate")
    private boolean validateFlag = true;

    @Column(name = "pay_on_receipt_only", nullable = false)
    private boolean payOnReceiptOnly;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReceiptImportRunStatus status = ReceiptImportRunStatus.Completed;

    @Column(name = "invoices_created", nullable = false)
    private int invoicesCreated;

    @Column(nullable = false)
    private int errors;

    @Column(name = "total_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public boolean isAutomatic() { return automatic; }
    public void setAutomatic(boolean automatic) { this.automatic = automatic; }
    public Long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(Long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public Long getSupplierId() { return supplierId; }
    public void setSupplierId(Long supplierId) { this.supplierId = supplierId; }
    public Long getSupplierSiteId() { return supplierSiteId; }
    public void setSupplierSiteId(Long supplierSiteId) { this.supplierSiteId = supplierSiteId; }
    public Long getReceiptId() { return receiptId; }
    public void setReceiptId(Long receiptId) { this.receiptId = receiptId; }
    public LocalDate getReceiptFrom() { return receiptFrom; }
    public void setReceiptFrom(LocalDate receiptFrom) { this.receiptFrom = receiptFrom; }
    public LocalDate getReceiptTo() { return receiptTo; }
    public void setReceiptTo(LocalDate receiptTo) { this.receiptTo = receiptTo; }
    public ReceiptImportGrouping getGroupBy() { return groupBy; }
    public void setGroupBy(ReceiptImportGrouping groupBy) { this.groupBy = groupBy; }
    public LocalDate getInvoiceDate() { return invoiceDate; }
    public void setInvoiceDate(LocalDate invoiceDate) { this.invoiceDate = invoiceDate; }
    public LocalDate getGlDate() { return glDate; }
    public void setGlDate(LocalDate glDate) { this.glDate = glDate; }
    @JsonProperty("validate")
    public boolean isValidateFlag() { return validateFlag; }
    public void setValidateFlag(boolean validateFlag) { this.validateFlag = validateFlag; }
    public boolean isPayOnReceiptOnly() { return payOnReceiptOnly; }
    public void setPayOnReceiptOnly(boolean payOnReceiptOnly) { this.payOnReceiptOnly = payOnReceiptOnly; }
    public ReceiptImportRunStatus getStatus() { return status; }
    public void setStatus(ReceiptImportRunStatus status) { this.status = status; }
    public int getInvoicesCreated() { return invoicesCreated; }
    public void setInvoicesCreated(int invoicesCreated) { this.invoicesCreated = invoicesCreated; }
    public int getErrors() { return errors; }
    public void setErrors(int errors) { this.errors = errors; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
}
