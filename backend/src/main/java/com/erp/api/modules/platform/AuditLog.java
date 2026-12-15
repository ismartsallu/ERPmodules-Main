package com.erp.api.modules.platform;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "platform_audit_log", indexes = {
        @Index(name = "ix_platform_audit_table_rec", columnList = "table_name,record_id")
})
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "table_name", nullable = false, length = 128)
    private String tableName = "";

    @Column(name = "record_id", nullable = false, length = 128)
    private String recordId = "";

    @Column(nullable = false, length = 16)
    private String action = "";

    @Column(name = "before_json", columnDefinition = "LONGTEXT")
    private String beforeJson;

    @Column(name = "after_json", columnDefinition = "LONGTEXT")
    private String afterJson;

    @Column(name = "user_id")
    private Long userId;

    @Column(length = 64)
    private String ip;

    @Column(nullable = false)
    private Instant at = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTableName() { return tableName; }
    public void setTableName(String tableName) { this.tableName = tableName; }
    public String getRecordId() { return recordId; }
    public void setRecordId(String recordId) { this.recordId = recordId; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getBeforeJson() { return beforeJson; }
    public void setBeforeJson(String beforeJson) { this.beforeJson = beforeJson; }
    public String getAfterJson() { return afterJson; }
    public void setAfterJson(String afterJson) { this.afterJson = afterJson; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }
    public Instant getAt() { return at; }
    public void setAt(Instant at) { this.at = at; }
}
