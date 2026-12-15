package com.erp.api.modules.gl;

import com.erp.api.modules.org.Ledger;
import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.reports.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class TrialBalanceReport implements ErpReport {
    private final LedgerRepository ledgers;
    private final AccessService access;
    private final GlBalanceService balanceService;

    public TrialBalanceReport(LedgerRepository ledgers, AccessService access, GlBalanceService balanceService) {
        this.ledgers = ledgers;
        this.access = access;
        this.balanceService = balanceService;
    }

    @Override public String code() { return "trial-balance"; }
    @Override public String title() { return "Trial balance"; }
    @Override public String module() { return "General Ledger"; }
    @Override public String permission() { return GlPerm.VIEW; }

    @Override
    public List<ReportParameter> parameters() {
        return List.of(
                new ReportParameter("ledger", "Ledger", ParamType.Select, true, "/api/org/ledgers"),
                new ReportParameter("period", "Period id", ParamType.Number, true)
        );
    }

    @Override
    public ReportResult run(Map<String, String> args) {
        long ledgerId = parseLong(args.get("ledger"), "Ledger must be a valid id.");
        long periodId = parseLong(args.get("period"), "Period must be a valid period id.");
        Ledger l = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        access.ensure(GlPerm.VIEW, ScopeType.LegalEntity, l.getLegalEntityId());

        List<GlBalanceService.GlBalanceRow> rows = balanceService.get(ledgerId, periodId, BalanceType.Actual, 0L, null);
        List<Object[]> out = new ArrayList<>();
        BigDecimal open = BigDecimal.ZERO, dr = BigDecimal.ZERO, cr = BigDecimal.ZERO, end = BigDecimal.ZERO;
        for (GlBalanceService.GlBalanceRow r : rows) {
            out.add(new Object[]{r.code(), r.description(), r.opening(), r.periodDr(), r.periodCr(), r.ending()});
            open = open.add(r.opening());
            dr = dr.add(r.periodDr());
            cr = cr.add(r.periodCr());
            end = end.add(r.ending());
        }
        out.add(new Object[]{"Total", null, open, dr, cr, end});

        return new ReportResult(
                List.of(
                        new ReportColumn("code", "Account"),
                        new ReportColumn("description", "Description"),
                        new ReportColumn("opening", "Opening (Dr-Cr)", "number"),
                        new ReportColumn("dr", "Period Dr", "number"),
                        new ReportColumn("cr", "Period Cr", "number"),
                        new ReportColumn("ending", "Ending (Dr-Cr)", "number")
                ),
                out
        );
    }

    static long parseLong(String s, String msg) {
        try { return Long.parseLong(s); }
        catch (Exception e) { throw new DomainException(msg); }
    }
}
