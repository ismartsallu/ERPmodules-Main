package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "inv_move_orders", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_mo_number", columnNames = "number")
}, indexes = {
        @Index(name = "ix_inv_mo_org_status", columnList = "org_id, status")
})
public class MoveOrder extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MoveOrderType type = MoveOrderType.Requisition;

    @Column(length = 500)
    private String description;

    @Column(name = "requested_by")
    private Long requestedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private MoveOrderStatus status = MoveOrderStatus.Draft;

    @Column(name = "date_required")
    private LocalDate dateRequired;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public MoveOrderType getType() { return type; }
    public void setType(MoveOrderType type) { this.type = type; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Long getRequestedBy() { return requestedBy; }
    public void setRequestedBy(Long requestedBy) { this.requestedBy = requestedBy; }
    public MoveOrderStatus getStatus() { return status; }
    public void setStatus(MoveOrderStatus status) { this.status = status; }
    public LocalDate getDateRequired() { return dateRequired; }
    public void setDateRequired(LocalDate dateRequired) { this.dateRequired = dateRequired; }
}
