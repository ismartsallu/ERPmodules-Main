package com.erp.api.modules.reports;

import java.util.List;

public record ReportResult(List<ReportColumn> columns, List<Object[]> rows) {}
