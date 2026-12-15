package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "inv_physical_inventories", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_phys_number", columnNames = "number")
}, indexes = {
        @Index(name = "ix_inv_phys_org_status", columnList = "org_id, status")
})
public class PhysicalInventory extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Column(nullable = false, length = 240)
    private String description = "";

    @Column(name = "all_sub_inventories", nullable = false)
    private boolean allSubInventories = true;

    @Column(name = "freeze_transactions", nullable = false)
    private boolean freezeTransactions = true;

    @Column(name = "snapshot_date")
    private LocalDate snapshotDate;

    @Column(name = "snapshot_at")
    private Instant snapshotAt;

    @Column(name = "approval_tolerance_pct", precision = 9, scale = 4)
    private BigDecimal approvalTolerancePct;

    @Column(name = "approval_tolerance_value", precision = 18, scale = 2)
    private BigDecimal approvalToleranceValue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PhysicalInventoryStatus status = PhysicalInventoryStatus.Draft;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isAllSubInventories() { return allSubInventories; }
    public void setAllSubInventories(boolean allSubInventories) { this.allSubInventories = allSubInventories; }
    public boolean isFreezeTransactions() { return freezeTransactions; }
    public void setFreezeTransactions(boolean freezeTransactions) { this.freezeTransactions = freezeTransactions; }
    public LocalDate getSnapshotDate() { return snapshotDate; }
    public void setSnapshotDate(LocalDate snapshotDate) { this.snapshotDate = snapshotDate; }
    public Instant getSnapshotAt() { return snapshotAt; }
    public void setSnapshotAt(Instant snapshotAt) { this.snapshotAt = snapshotAt; }
    public BigDecimal getApprovalTolerancePct() { return approvalTolerancePct; }
    public void setApprovalTolerancePct(BigDecimal approvalTolerancePct) { this.approvalTolerancePct = approvalTolerancePct; }
    public BigDecimal getApprovalToleranceValue() { return approvalToleranceValue; }
    public void setApprovalToleranceValue(BigDecimal approvalToleranceValue) { this.approvalToleranceValue = approvalToleranceValue; }
    public PhysicalInventoryStatus getStatus() { return status; }
    public void setStatus(PhysicalInventoryStatus status) { this.status = status; }
}
