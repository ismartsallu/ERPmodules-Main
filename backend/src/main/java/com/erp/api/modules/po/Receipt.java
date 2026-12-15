package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "po_receipts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_receipts_number", columnNames = "number")
})
public class Receipt extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Column(name = "org_id")
    private Long orgId;

    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(name = "receipt_date", nullable = false)
    private LocalDate receiptDate;

    @Column(name = "packing_slip", length = 60)
    private String packingSlip;

    @Column(length = 1000)
    private String notes;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public Long getOrgId() { return orgId; }
    public void setOrgId(Long orgId) { this.orgId = orgId; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public LocalDate getReceiptDate() { return receiptDate; }
    public void setReceiptDate(LocalDate receiptDate) { this.receiptDate = receiptDate; }
    public String getPackingSlip() { return packingSlip; }
    public void setPackingSlip(String packingSlip) { this.packingSlip = packingSlip; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
