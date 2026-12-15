package com.erp.api.modules.reports;

import java.util.List;
import java.util.Map;

public interface ErpReport {
    String code();
    String title();
    String module();
    String permission();
    List<ReportParameter> parameters();
    ReportResult run(Map<String, String> args);
}
