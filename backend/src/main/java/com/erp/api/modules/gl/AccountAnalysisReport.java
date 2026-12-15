package com.erp.api.modules.gl;

import com.erp.api.modules.org.Ledger;
import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.reports.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class AccountAnalysisReport implements ErpReport {
    private final LedgerRepository ledgers;
    private final AccessService access;
    private final GlBalanceService balanceService;

    public AccountAnalysisReport(LedgerRepository ledgers, AccessService access, GlBalanceService balanceService) {
        this.ledgers = ledgers;
        this.access = access;
        this.balanceService = balanceService;
    }

    @Override public String code() { return "account-analysis-by-segment"; }
    @Override public String title() { return "Account analysis by segment"; }
    @Override public String module() { return "General Ledger"; }
    @Override public String permission() { return GlPerm.VIEW; }

    @Override
    public List<ReportParameter> parameters() {
        return List.of(
                new ReportParameter("ledger", "Ledger", ParamType.Select, true, "/api/org/ledgers"),
                new ReportParameter("period", "Period id", ParamType.Number, true),
                new ReportParameter("segment", "Segment number", ParamType.Number, true)
        );
    }

    @Override
    public ReportResult run(Map<String, String> args) {
        long ledgerId = TrialBalanceReport.parseLong(args.get("ledger"), "Ledger must be a valid id.");
        long periodId = TrialBalanceReport.parseLong(args.get("period"), "Period must be a valid period id.");
        int seg;
        try { seg = Integer.parseInt(args.get("segment")); }
        catch (Exception e) { throw new DomainException("Segment number must be a whole number."); }

        Ledger l = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        access.ensure(GlPerm.VIEW, ScopeType.LegalEntity, l.getLegalEntityId());

        List<GlBalanceService.RollupNode> nodes = balanceService.rollup(ledgerId, periodId, seg, null);
        List<Object[]> out = nodes.stream()
                .map(n -> new Object[]{
                        "  ".repeat(n.level()) + n.value(),
                        n.description(),
                        n.isSummary() ? "Yes" : "No",
                        n.opening(), n.periodDr(), n.periodCr(), n.ending()
                })
                .toList();

        return new ReportResult(
                List.of(
                        new ReportColumn("value", "Value"),
                        new ReportColumn("description", "Description"),
                        new ReportColumn("parent", "Parent"),
                        new ReportColumn("opening", "Opening (Dr-Cr)", "number"),
                        new ReportColumn("dr", "Period Dr", "number"),
                        new ReportColumn("cr", "Period Cr", "number"),
                        new ReportColumn("ending", "Ending (Dr-Cr)", "number")
                ),
                out
        );
    }
}
