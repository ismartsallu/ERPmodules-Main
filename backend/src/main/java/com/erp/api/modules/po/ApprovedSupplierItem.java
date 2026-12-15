package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "po_approved_supplier_items", indexes = {
        @Index(name = "ix_po_asl_sup", columnList = "supplier_id"),
        @Index(name = "ix_po_asl_item", columnList = "item_id")
})
public class ApprovedSupplierItem extends AuditableEntity {
    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(name = "site_id")
    private Long siteId;

    @Column(name = "item_id")
    private Long itemId;

    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "org_id")
    private Long orgId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AslStatus status = AslStatus.Approved;

    @Column(length = 500)
    private String notes;

    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public Long getOrgId() { return orgId; }
    public void setOrgId(Long orgId) { this.orgId = orgId; }
    public AslStatus getStatus() { return status; }
    public void setStatus(AslStatus status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
