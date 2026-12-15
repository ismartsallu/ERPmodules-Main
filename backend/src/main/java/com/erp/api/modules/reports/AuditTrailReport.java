package com.erp.api.modules.reports;

import com.erp.api.modules.platform.*;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Component
public class AuditTrailReport implements ErpReport {
    private final AuditLogRepository auditLogs;
    private final AppUserRepository users;

    public AuditTrailReport(AuditLogRepository auditLogs, AppUserRepository users) {
        this.auditLogs = auditLogs;
        this.users = users;
    }

    @Override public String code() { return "audit-trail"; }
    @Override public String title() { return "Audit trail"; }
    @Override public String module() { return "Platform"; }
    @Override public String permission() { return Perm.VIEW_AUDIT; }

    @Override
    public List<ReportParameter> parameters() {
        return List.of(
                new ReportParameter("table", "Table", ParamType.Text),
                new ReportParameter("user", "User email", ParamType.Text),
                new ReportParameter("from", "From date", ParamType.Date, true),
                new ReportParameter("to", "To date", ParamType.Date, true)
        );
    }

    @Override
    public ReportResult run(Map<String, String> args) {
        Instant fromAt = LocalDate.parse(args.get("from")).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant toAt = LocalDate.parse(args.get("to")).plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        String table = args.get("table");
        String email = args.get("user") != null ? args.get("user").trim().toLowerCase(Locale.ROOT) : null;

        Map<Long, String> emails = new HashMap<>();
        users.findAll().forEach(u -> emails.put(u.getId(), u.getEmail()));

        List<Object[]> rows = auditLogs.findAll().stream()
                .filter(a -> !a.getAt().isBefore(fromAt) && a.getAt().isBefore(toAt))
                .filter(a -> table == null || a.getTableName().equals(table))
                .filter(a -> {
                    if (email == null) return true;
                    String ue = a.getUserId() != null ? emails.get(a.getUserId()) : null;
                    return ue != null && ue.toLowerCase(Locale.ROOT).equals(email);
                })
                .sorted(Comparator.comparing(AuditLog::getAt).reversed())
                .limit(ReportRunner.MAX_ROWS + 1L)
                .map(a -> new Object[]{
                        a.getAt(),
                        a.getUserId() != null ? emails.get(a.getUserId()) : null,
                        a.getTableName(),
                        a.getRecordId(),
                        a.getAction()
                })
                .toList();

        return new ReportResult(
                List.of(
                        new ReportColumn("at", "When (UTC)"),
                        new ReportColumn("user", "User"),
                        new ReportColumn("table", "Table"),
                        new ReportColumn("record", "Record"),
                        new ReportColumn("action", "Action")
                ),
                rows
        );
    }
}
