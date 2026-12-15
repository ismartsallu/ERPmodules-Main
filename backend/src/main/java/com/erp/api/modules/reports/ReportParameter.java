package com.erp.api.modules.reports;

public record ReportParameter(String name, String label, ParamType type, boolean required, String optionsUrl) {
    public ReportParameter(String name, String label, ParamType type) {
        this(name, label, type, false, null);
    }

    public ReportParameter(String name, String label, ParamType type, boolean required) {
        this(name, label, type, required, null);
    }
}
