package com.erp.api.modules.files;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "files_attachments", indexes = {
        @Index(name = "ix_files_att_entity", columnList = "entity_type, entity_id, line_id")
})
public class Attachment extends AuditableEntity {
    @Column(name = "entity_type", nullable = false, length = 50)
    private String entityType = "";

    @Column(name = "entity_id", nullable = false)
    private long entityId;

    @Column(name = "line_id")
    private Long lineId;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName = "";

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType = "";

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "storage_key", nullable = false, length = 50)
    private String storageKey = "";

    @Column(length = 50)
    private String category;

    @Column(length = 500)
    private String description;

    @Column(name = "print_with_document", nullable = false)
    private boolean printWithDocument;

    @Column(name = "is_deleted", nullable = false)
    @JsonProperty("isDeleted")
    private boolean isDeleted;

    public String getEntityType() { return entityType; }
    public void setEntityType(String entityType) { this.entityType = entityType; }
    public long getEntityId() { return entityId; }
    public void setEntityId(long entityId) { this.entityId = entityId; }
    public Long getLineId() { return lineId; }
    public void setLineId(Long lineId) { this.lineId = lineId; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public String getStorageKey() { return storageKey; }
    public void setStorageKey(String storageKey) { this.storageKey = storageKey; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isPrintWithDocument() { return printWithDocument; }
    public void setPrintWithDocument(boolean printWithDocument) { this.printWithDocument = printWithDocument; }
    @JsonProperty("isDeleted")
    public boolean isDeleted() { return isDeleted; }
    public void setDeleted(boolean deleted) { isDeleted = deleted; }
}
