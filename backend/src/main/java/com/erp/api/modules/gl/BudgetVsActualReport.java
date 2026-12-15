package com.erp.api.modules.gl;

import com.erp.api.modules.org.AccountingPeriod;
import com.erp.api.modules.org.AccountingPeriodRepository;
import com.erp.api.modules.org.Ledger;
import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.modules.reports.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Component
public class BudgetVsActualReport implements ErpReport {
    private final BudgetVersionRepository versions;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final GlBalanceRepository balances;
    private final CodeCombinationRepository combos;

    public BudgetVsActualReport(
            BudgetVersionRepository versions,
            LedgerRepository ledgers,
            AccountingPeriodRepository periods,
            GlBalanceRepository balances,
            CodeCombinationRepository combos
    ) {
        this.versions = versions;
        this.ledgers = ledgers;
        this.periods = periods;
        this.balances = balances;
        this.combos = combos;
    }

    @Override public String code() { return "gl-budget-vs-actual"; }
    @Override public String title() { return "Budget vs actual"; }
    @Override public String module() { return "General Ledger"; }
    @Override public String permission() { return GlPerm.VIEW; }

    @Override
    public List<ReportParameter> parameters() {
        return List.of(
                new ReportParameter("ledger", "Ledger", ParamType.Select, true, "/api/org/ledgers"),
                new ReportParameter("version", "Budget version id", ParamType.Number, true),
                new ReportParameter("fromPeriod", "From period no.", ParamType.Number),
                new ReportParameter("toPeriod", "To period no.", ParamType.Number)
        );
    }

    @Override
    public ReportResult run(Map<String, String> args) {
        long ledgerId = TrialBalanceReport.parseLong(args.get("ledger"), "Ledger must be a valid id.");
        long versionId = TrialBalanceReport.parseLong(args.get("version"), "Version must be a valid id.");
        int lo = args.get("fromPeriod") != null ? Integer.parseInt(args.get("fromPeriod")) : 1;
        int hi = args.get("toPeriod") != null ? Integer.parseInt(args.get("toPeriod")) : 13;

        BudgetVersion v = versions.findById(versionId)
                .filter(x -> x.getLedgerId() == ledgerId)
                .orElseThrow(() -> new DomainException("Budget version not found for this ledger."));
        Ledger l = ledgers.findById(ledgerId).orElseThrow();
        List<Long> pIds = periods.findByCalendar(l.getCalendarId(), v.getFiscalYear()).stream()
                .filter(p -> p.getPeriodNum() >= lo && p.getPeriodNum() <= hi)
                .map(AccountingPeriod::getId)
                .toList();

        List<GlBalance> bRows = pIds.isEmpty() ? List.of() : balances.findByLedgerIdAndPeriodIdIn(ledgerId, pIds);
        Map<Long, BigDecimal[]> byAcct = new HashMap<>(); // [bud, enc, act]
        for (GlBalance b : bRows) {
            if (b.getBalanceType() == BalanceType.Budget && b.getBudgetVersionId() != versionId) continue;
            BigDecimal[] arr = byAcct.computeIfAbsent(b.getCodeCombinationId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            BigDecimal net = b.getPeriodDr().subtract(b.getPeriodCr());
            if (b.getBalanceType() == BalanceType.Budget) arr[0] = arr[0].add(net);
            else if (b.getBalanceType() == BalanceType.Encumbrance) arr[1] = arr[1].add(net);
            else arr[2] = arr[2].add(net);
        }

        Map<Long, String> codes = new HashMap<>();
        if (!byAcct.isEmpty()) combos.findByIdIn(byAcct.keySet()).forEach(c -> codes.put(c.getId(), c.getCode()));

        List<Object[]> out = byAcct.entrySet().stream()
                .sorted(Comparator.comparing(e -> codes.getOrDefault(e.getKey(), "")))
                .map(e -> {
                    BigDecimal bud = e.getValue()[0], enc = e.getValue()[1], act = e.getValue()[2];
                    BigDecimal avail = bud.subtract(enc).subtract(act);
                    BigDecimal pct = bud.compareTo(BigDecimal.ZERO) == 0 ? null
                            : enc.add(act).divide(bud, 4, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);
                    return new Object[]{codes.getOrDefault(e.getKey(), ""), bud, enc, act, avail, pct};
                })
                .toList();

        return new ReportResult(
                List.of(
                        new ReportColumn("account", "Account"),
                        new ReportColumn("budget", "Budget", "number"),
                        new ReportColumn("encumbrance", "Encumbrance", "number"),
                        new ReportColumn("actual", "Actual", "number"),
                        new ReportColumn("available", "Available", "number"),
                        new ReportColumn("pctUsed", "% used", "number")
                ),
                out
        );
    }
}
