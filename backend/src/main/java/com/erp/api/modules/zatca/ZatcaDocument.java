package com.erp.api.modules.zatca;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "zatca_documents", indexes = {
        @Index(name = "ix_zatca_doc_txn", columnList = "transaction_id", unique = true),
        @Index(name = "ix_zatca_doc_uuid", columnList = "doc_uuid", unique = true),
        @Index(name = "ix_zatca_doc_dev_icv", columnList = "device_id, icv", unique = true),
        @Index(name = "ix_zatca_doc_status_next", columnList = "status, next_attempt_at")
})
public class ZatcaDocument extends AuditableEntity {
    @Column(name = "transaction_id", nullable = false, unique = true)
    private long transactionId;

    @Column(name = "device_id", nullable = false)
    private long deviceId;

    @Column(name = "doc_uuid", nullable = false, length = 36, unique = true)
    private String uuid = UUID.randomUUID().toString();

    @Column(nullable = false)
    private long icv;

    @Column(name = "previous_invoice_hash", nullable = false, length = 100)
    private String previousInvoiceHash = "";

    @Column(name = "invoice_hash", nullable = false, length = 100)
    private String invoiceHash = "";

    @Column(name = "qr_code", nullable = false, columnDefinition = "LONGTEXT")
    private String qrCode = "";

    @Column(name = "signed_xml", nullable = false, columnDefinition = "LONGTEXT")
    private String signedXml = "";

    @Column(name = "cleared_xml", columnDefinition = "LONGTEXT")
    private String clearedXml;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ZatcaInvoiceKind kind = ZatcaInvoiceKind.Standard;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ZatcaDocumentStatus status = ZatcaDocumentStatus.Pending;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(columnDefinition = "LONGTEXT")
    private String warnings;

    @Column(columnDefinition = "LONGTEXT")
    private String errors;

    @Column(name = "response_json", columnDefinition = "LONGTEXT")
    private String responseJson;

    public long getTransactionId() { return transactionId; }
    public void setTransactionId(long transactionId) { this.transactionId = transactionId; }
    public long getDeviceId() { return deviceId; }
    public void setDeviceId(long deviceId) { this.deviceId = deviceId; }
    public String getUuid() { return uuid; }
    public void setUuid(String uuid) { this.uuid = uuid; }
    public long getIcv() { return icv; }
    public void setIcv(long icv) { this.icv = icv; }
    public String getPreviousInvoiceHash() { return previousInvoiceHash; }
    public void setPreviousInvoiceHash(String previousInvoiceHash) { this.previousInvoiceHash = previousInvoiceHash; }
    public String getInvoiceHash() { return invoiceHash; }
    public void setInvoiceHash(String invoiceHash) { this.invoiceHash = invoiceHash; }
    public String getQrCode() { return qrCode; }
    public void setQrCode(String qrCode) { this.qrCode = qrCode; }
    public String getSignedXml() { return signedXml; }
    public void setSignedXml(String signedXml) { this.signedXml = signedXml; }
    public String getClearedXml() { return clearedXml; }
    public void setClearedXml(String clearedXml) { this.clearedXml = clearedXml; }
    public ZatcaInvoiceKind getKind() { return kind; }
    public void setKind(ZatcaInvoiceKind kind) { this.kind = kind; }
    public ZatcaDocumentStatus getStatus() { return status; }
    public void setStatus(ZatcaDocumentStatus status) { this.status = status; }
    public int getAttempts() { return attempts; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public Instant getLastAttemptAt() { return lastAttemptAt; }
    public void setLastAttemptAt(Instant lastAttemptAt) { this.lastAttemptAt = lastAttemptAt; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public void setNextAttemptAt(Instant nextAttemptAt) { this.nextAttemptAt = nextAttemptAt; }
    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }
    public String getWarnings() { return warnings; }
    public void setWarnings(String warnings) { this.warnings = warnings; }
    public String getErrors() { return errors; }
    public void setErrors(String errors) { this.errors = errors; }
    public String getResponseJson() { return responseJson; }
    public void setResponseJson(String responseJson) { this.responseJson = responseJson; }
}
