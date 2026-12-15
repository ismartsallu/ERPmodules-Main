package com.erp.api.modules.reports;

public record ReportColumn(String key, String label, String type) {
    public ReportColumn(String key, String label) {
        this(key, label, "text");
    }
}
