package com.erp.api.modules.reports;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.Perm;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class PeriodStatusReport implements ErpReport {
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final LedgerPeriodStatusRepository statuses;

    public PeriodStatusReport(LedgerRepository ledgers, AccountingPeriodRepository periods, LedgerPeriodStatusRepository statuses) {
        this.ledgers = ledgers;
        this.periods = periods;
        this.statuses = statuses;
    }

    @Override public String code() { return "period-status"; }
    @Override public String title() { return "Period status by ledger"; }
    @Override public String module() { return "Organisation"; }
    @Override public String permission() { return Perm.ORG_VIEW; }

    @Override
    public List<ReportParameter> parameters() {
        return List.of(
                new ReportParameter("ledger", "Ledger", ParamType.Select, true, "/api/org/ledgers"),
                new ReportParameter("year", "Fiscal year", ParamType.Number)
        );
    }

    @Override
    public ReportResult run(Map<String, String> args) {
        long ledgerId;
        try {
            ledgerId = Long.parseLong(args.get("ledger"));
        } catch (Exception e) {
            throw new DomainException("Ledger must be a valid id.");
        }
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        Integer year = args.get("year") != null ? (int) Double.parseDouble(args.get("year")) : null;

        Map<Long, PeriodStatus> statusMap = new HashMap<>();
        statuses.findByLedgerId(ledgerId).forEach(s -> statusMap.put(s.getPeriodId(), s.getStatus()));

        List<AccountingPeriod> list = periods.findByCalendar(ledger.getCalendarId(), year);

        List<Object[]> rows = new ArrayList<>();
        for (AccountingPeriod p : list) {
            PeriodStatus st = statusMap.getOrDefault(p.getId(), PeriodStatus.NeverOpened);
            rows.add(new Object[]{p.getFiscalYear(), p.getPeriodNum(), p.getName(), p.getStartDate(), p.getEndDate(), st.name()});
        }

        return new ReportResult(
                List.of(
                        new ReportColumn("year", "Fiscal year", "number"),
                        new ReportColumn("num", "Period #", "number"),
                        new ReportColumn("name", "Period"),
                        new ReportColumn("from", "From", "date"),
                        new ReportColumn("to", "To", "date"),
                        new ReportColumn("status", "Status")
                ),
                rows
        );
    }
}
