package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "hr_attendance_imports")
public class AttendanceImport extends AuditableEntity {
    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PunchSource source = PunchSource.Device;

    @Column(name = "row_count", nullable = false)
    private int rowCount;

    @Column(name = "imported_count", nullable = false)
    private int importedCount;

    @Column(name = "duplicate_count", nullable = false)
    private int duplicateCount;

    @Column(name = "error_count", nullable = false)
    private int errorCount;

    @Column(columnDefinition = "TEXT")
    private String errors;

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public PunchSource getSource() { return source; }
    public void setSource(PunchSource source) { this.source = source; }
    public int getRowCount() { return rowCount; }
    public void setRowCount(int rowCount) { this.rowCount = rowCount; }
    public int getImportedCount() { return importedCount; }
    public void setImportedCount(int importedCount) { this.importedCount = importedCount; }
    public int getDuplicateCount() { return duplicateCount; }
    public void setDuplicateCount(int duplicateCount) { this.duplicateCount = duplicateCount; }
    public int getErrorCount() { return errorCount; }
    public void setErrorCount(int errorCount) { this.errorCount = errorCount; }
    public String getErrors() { return errors; }
    public void setErrors(String errors) { this.errors = errors; }
}
