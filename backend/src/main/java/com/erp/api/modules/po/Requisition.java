package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "po_requisitions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_requisitions_number", columnNames = "number")
})
public class Requisition extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequisitionType type = RequisitionType.Item;

    @Column(nullable = false, length = 500)
    private String description = "";

    @Column(name = "preparer_user_id", nullable = false)
    private long preparerUserId;

    @Column(name = "requester_employee_id")
    private Long requesterEmployeeId;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequisitionStatus status = RequisitionStatus.Draft;

    @Column(name = "is_emergency", nullable = false)
    @JsonProperty("isEmergency")
    private boolean isEmergency;

    @Column(name = "emergency_reason", length = 500)
    private String emergencyReason;

    @Column(name = "approved_at")
    private Instant approvedAt;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public RequisitionType getType() { return type; }
    public void setType(RequisitionType type) { this.type = type; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public long getPreparerUserId() { return preparerUserId; }
    public void setPreparerUserId(long preparerUserId) { this.preparerUserId = preparerUserId; }
    public Long getRequesterEmployeeId() { return requesterEmployeeId; }
    public void setRequesterEmployeeId(Long requesterEmployeeId) { this.requesterEmployeeId = requesterEmployeeId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public RequisitionStatus getStatus() { return status; }
    public void setStatus(RequisitionStatus status) { this.status = status; }
    @JsonProperty("isEmergency")
    public boolean isEmergency() { return isEmergency; }
    public void setEmergency(boolean emergency) { isEmergency = emergency; }
    public String getEmergencyReason() { return emergencyReason; }
    public void setEmergencyReason(String emergencyReason) { this.emergencyReason = emergencyReason; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
}
