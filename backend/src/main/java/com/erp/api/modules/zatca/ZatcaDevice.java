package com.erp.api.modules.zatca;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "zatca_devices", indexes = {
        @Index(name = "ix_zatca_device_sn", columnList = "serial_number", unique = true)
})
public class ZatcaDevice extends AuditableEntity {
    public static final String DEFAULT_PIH = "NWZlY2ViNjZmZmM4NmYzOGQ5NTI3ODZjNmQ2OTZjNzljMmRiYzIzOWRkNGU5MWI0NjcyOWQ3M2EyN2ZiNTdlOQ==";

    @Column(name = "legal_entity_id", nullable = false)
    private long legalEntityId;

    @Column(name = "operating_unit_id")
    private Long operatingUnitId;

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "serial_number", nullable = false, length = 200, unique = true)
    private String serialNumber = "";

    @Column(name = "common_name", nullable = false, length = 200)
    private String commonName = "";

    @Column(name = "organization_unit", nullable = false, length = 200)
    private String organizationUnit = "";

    @Column(name = "invoice_types", nullable = false, length = 4)
    private String invoiceTypes = "1100";

    @Column(name = "private_key_encrypted", columnDefinition = "LONGTEXT")
    private String privateKeyEncrypted;

    @Column(columnDefinition = "LONGTEXT")
    private String csr;

    @Column(name = "compliance_csid", columnDefinition = "LONGTEXT")
    private String complianceCsid;

    @Column(name = "compliance_secret_encrypted", columnDefinition = "LONGTEXT")
    private String complianceSecretEncrypted;

    @Column(name = "compliance_request_id", length = 100)
    private String complianceRequestId;

    @Column(name = "production_csid", columnDefinition = "LONGTEXT")
    private String productionCsid;

    @Column(name = "production_secret_encrypted", columnDefinition = "LONGTEXT")
    private String productionSecretEncrypted;

    @Column(name = "certificate_expires_at")
    private Instant certificateExpiresAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ZatcaDeviceStatus status = ZatcaDeviceStatus.New;

    @Version
    @Column(name = "row_version")
    private Long version;

    @Column(name = "last_icv", nullable = false)
    private long lastIcv;

    @Column(name = "last_invoice_hash", nullable = false, length = 100)
    private String lastInvoiceHash = DEFAULT_PIH;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getLegalEntityId() { return legalEntityId; }
    public void setLegalEntityId(long legalEntityId) { this.legalEntityId = legalEntityId; }
    public Long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(Long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }
    public String getCommonName() { return commonName; }
    public void setCommonName(String commonName) { this.commonName = commonName; }
    public String getOrganizationUnit() { return organizationUnit; }
    public void setOrganizationUnit(String organizationUnit) { this.organizationUnit = organizationUnit; }
    public String getInvoiceTypes() { return invoiceTypes; }
    public void setInvoiceTypes(String invoiceTypes) { this.invoiceTypes = invoiceTypes; }
    public String getPrivateKeyEncrypted() { return privateKeyEncrypted; }
    public void setPrivateKeyEncrypted(String privateKeyEncrypted) { this.privateKeyEncrypted = privateKeyEncrypted; }
    public String getCsr() { return csr; }
    public void setCsr(String csr) { this.csr = csr; }
    public String getComplianceCsid() { return complianceCsid; }
    public void setComplianceCsid(String complianceCsid) { this.complianceCsid = complianceCsid; }
    public String getComplianceSecretEncrypted() { return complianceSecretEncrypted; }
    public void setComplianceSecretEncrypted(String complianceSecretEncrypted) { this.complianceSecretEncrypted = complianceSecretEncrypted; }
    public String getComplianceRequestId() { return complianceRequestId; }
    public void setComplianceRequestId(String complianceRequestId) { this.complianceRequestId = complianceRequestId; }
    public String getProductionCsid() { return productionCsid; }
    public void setProductionCsid(String productionCsid) { this.productionCsid = productionCsid; }
    public String getProductionSecretEncrypted() { return productionSecretEncrypted; }
    public void setProductionSecretEncrypted(String productionSecretEncrypted) { this.productionSecretEncrypted = productionSecretEncrypted; }
    public Instant getCertificateExpiresAt() { return certificateExpiresAt; }
    public void setCertificateExpiresAt(Instant certificateExpiresAt) { this.certificateExpiresAt = certificateExpiresAt; }
    public ZatcaDeviceStatus getStatus() { return status; }
    public void setStatus(ZatcaDeviceStatus status) { this.status = status; }
    public long getLastIcv() { return lastIcv; }
    public void setLastIcv(long lastIcv) { this.lastIcv = lastIcv; }
    public String getLastInvoiceHash() { return lastInvoiceHash; }
    public void setLastInvoiceHash(String lastInvoiceHash) { this.lastInvoiceHash = lastInvoiceHash; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
