package com.erp.api.modules.reports;

import com.erp.api.shared.DomainException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ReportRunner {
    public static final int MAX_ROWS = 10_000;

    private ReportRunner() {}

    public record ExecutionOutcome(ReportResult result, boolean truncated) {}

    public static ExecutionOutcome run(ErpReport r, Map<String, String> rawArgs) {
        Map<String, String> args = rawArgs == null ? new HashMap<>() : new HashMap<>(rawArgs);
        for (ReportParameter p : r.parameters()) {
            String v = args.get(p.name());
            if (v == null || v.isBlank()) {
                args.put(p.name(), null);
                if (p.required()) throw new DomainException(p.label() + " is required.");
                continue;
            }
            boolean ok = switch (p.type()) {
                case Number -> isValidNumber(v);
                case Date -> isValidDate(v);
                case Text, Select -> true;
            };
            if (!ok) {
                throw new DomainException(p.label() + " must be a valid " + p.type().name().toLowerCase(Locale.ROOT) + ".");
            }
        }
        ReportResult res = r.run(args);
        boolean truncated = res.rows().size() > MAX_ROWS;
        if (truncated) {
            List<Object[]> capped = res.rows().subList(0, MAX_ROWS);
            return new ExecutionOutcome(new ReportResult(res.columns(), capped), true);
        }
        return new ExecutionOutcome(res, false);
    }

    private static boolean isValidNumber(String s) {
        try {
            new BigDecimal(s.trim());
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static boolean isValidDate(String s) {
        try {
            LocalDate.parse(s.trim());
            return true;
        } catch (DateTimeParseException ex) {
            return false;
        }
    }
}
