package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "po_purchase_orders", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_purchase_orders_number", columnNames = "number")
})
public class PurchaseOrder extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(nullable = false)
    private int revision;

    @Column(name = "operating_unit_id", nullable = false)
    private long operatingUnitId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PoType type = PoType.Standard;

    @Column(name = "supplier_id", nullable = false)
    private long supplierId;

    @Column(name = "supplier_site_id", nullable = false)
    private long supplierSiteId;

    @Column(name = "buyer_user_id", nullable = false)
    private long buyerUserId;

    @Column(nullable = false, length = 3)
    private String currency = "SAR";

    @Column(name = "rate_type", length = 20)
    private String rateType;

    @Column(nullable = false, precision = 18, scale = 8)
    private BigDecimal rate = BigDecimal.ONE;

    @Column(name = "payment_term_id")
    private Long paymentTermId;

    @Column(length = 500)
    private String description;

    @Column(columnDefinition = "TEXT")
    private String terms;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "tax_total", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxTotal = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(name = "amount_limit", precision = 18, scale = 2)
    private BigDecimal amountLimit;

    @Column(name = "agreement_end_date")
    private LocalDate agreementEndDate;

    @Column(name = "blanket_id")
    private Long blanketId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PoStatus status = PoStatus.Draft;

    @Column(name = "is_emergency", nullable = false)
    @JsonProperty("isEmergency")
    private boolean isEmergency;

    @Column(name = "emergency_reason", length = 500)
    private String emergencyReason;

    @Column(name = "approved_at")
    private Instant approvedAt;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public int getRevision() { return revision; }
    public void setRevision(int revision) { this.revision = revision; }
    public long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public PoType getType() { return type; }
    public void setType(PoType type) { this.type = type; }
    public long getSupplierId() { return supplierId; }
    public void setSupplierId(long supplierId) { this.supplierId = supplierId; }
    public long getSupplierSiteId() { return supplierSiteId; }
    public void setSupplierSiteId(long supplierSiteId) { this.supplierSiteId = supplierSiteId; }
    public long getBuyerUserId() { return buyerUserId; }
    public void setBuyerUserId(long buyerUserId) { this.buyerUserId = buyerUserId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getRateType() { return rateType; }
    public void setRateType(String rateType) { this.rateType = rateType; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public Long getPaymentTermId() { return paymentTermId; }
    public void setPaymentTermId(Long paymentTermId) { this.paymentTermId = paymentTermId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getTerms() { return terms; }
    public void setTerms(String terms) { this.terms = terms; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getTaxTotal() { return taxTotal; }
    public void setTaxTotal(BigDecimal taxTotal) { this.taxTotal = taxTotal; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public BigDecimal getAmountLimit() { return amountLimit; }
    public void setAmountLimit(BigDecimal amountLimit) { this.amountLimit = amountLimit; }
    public LocalDate getAgreementEndDate() { return agreementEndDate; }
    public void setAgreementEndDate(LocalDate agreementEndDate) { this.agreementEndDate = agreementEndDate; }
    public Long getBlanketId() { return blanketId; }
    public void setBlanketId(Long blanketId) { this.blanketId = blanketId; }
    public PoStatus getStatus() { return status; }
    public void setStatus(PoStatus status) { this.status = status; }
    @JsonProperty("isEmergency")
    public boolean isEmergency() { return isEmergency; }
    public void setEmergency(boolean emergency) { isEmergency = emergency; }
    public String getEmergencyReason() { return emergencyReason; }
    public void setEmergencyReason(String emergencyReason) { this.emergencyReason = emergencyReason; }
    public Instant getApprovedAt() { return approvedAt; }
    public void setApprovedAt(Instant approvedAt) { this.approvedAt = approvedAt; }
}
