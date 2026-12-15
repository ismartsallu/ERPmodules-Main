package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "hr_wps_files", indexes = {
        @Index(name = "ix_hr_wps_run", columnList = "run_id")
})
public class WpsFile extends AuditableEntity {
    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName = "";

    @Column(nullable = false, length = 20)
    private String format = "SIF";

    @Column(name = "record_count", nullable = false)
    private int recordCount;

    @Column(name = "total_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content = "";

    public long getRunId() { return runId; }
    public void setRunId(long runId) { this.runId = runId; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
    public int getRecordCount() { return recordCount; }
    public void setRecordCount(int recordCount) { this.recordCount = recordCount; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
}
