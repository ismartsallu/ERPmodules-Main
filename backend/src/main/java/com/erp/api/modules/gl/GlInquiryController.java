package com.erp.api.modules.gl;

import com.erp.api.modules.org.Ledger;
import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api/gl/balances")
public class GlInquiryController {
    private final GlBalanceService balanceService;
    private final LedgerRepository ledgersRepo;
    private final CodeCombinationRepository combosRepo;
    private final AccessService access;

    public GlInquiryController(
            GlBalanceService balanceService,
            LedgerRepository ledgersRepo,
            CodeCombinationRepository combosRepo,
            AccessService access
    ) {
        this.balanceService = balanceService;
        this.ledgersRepo = ledgersRepo;
        this.combosRepo = combosRepo;
        this.access = access;
    }

    public record TrialBalanceResponse(List<GlBalanceService.GlBalanceRow> rows, GlBalanceService.Amounts totals, boolean balanced) {}
    public record AccountInquiryResponse(long ccid, List<GlBalanceService.InquiryRow> rows) {}

    private void scope(long ledgerId) {
        Ledger l = ledgersRepo.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        access.ensure(GlPerm.VIEW, ScopeType.LegalEntity, l.getLegalEntityId());
    }

    private static GlBalanceService.GlFilter parseFilter(HttpServletRequest req) {
        List<GlBalanceService.SegRange> ranges = new ArrayList<>();
        List<Long> parents = new ArrayList<>();
        for (Map.Entry<String, String[]> e : req.getParameterMap().entrySet()) {
            String k = e.getKey();
            if ("parent".equals(k)) {
                for (String p : e.getValue()) {
                    try { parents.add(Long.parseLong(p)); }
                    catch (NumberFormatException ex) { throw new DomainException("parent must be a segment value id."); }
                }
            } else if (k.toLowerCase(Locale.ROOT).startsWith("seg") && e.getValue().length > 0 && !e.getValue()[0].isEmpty()) {
                try {
                    int num = Integer.parseInt(k.substring(3));
                    String s = e.getValue()[0];
                    int idx = s.indexOf("..");
                    if (idx < 0) ranges.add(new GlBalanceService.SegRange(num, s, s));
                    else ranges.add(new GlBalanceService.SegRange(num, idx == 0 ? null : s.substring(0, idx), idx + 2 >= s.length() ? null : s.substring(idx + 2)));
                } catch (NumberFormatException ignored) {}
            }
        }
        return new GlBalanceService.GlFilter(ranges, parents);
    }

    @GetMapping("/trial-balance")
    @RequirePermission(GlPerm.VIEW)
    public TrialBalanceResponse trialBalance(@RequestParam long ledgerId, @RequestParam long periodId, HttpServletRequest req) {
        scope(ledgerId);
        List<GlBalanceService.GlBalanceRow> rows = balanceService.get(ledgerId, periodId, BalanceType.Actual, 0L, parseFilter(req));
        BigDecimal opening = BigDecimal.ZERO, dr = BigDecimal.ZERO, cr = BigDecimal.ZERO, ending = BigDecimal.ZERO;
        for (GlBalanceService.GlBalanceRow r : rows) {
            opening = opening.add(r.opening());
            dr = dr.add(r.periodDr());
            cr = cr.add(r.periodCr());
            ending = ending.add(r.ending());
        }
        return new TrialBalanceResponse(rows, new GlBalanceService.Amounts(opening, dr, cr, ending), dr.compareTo(cr) == 0);
    }

    @GetMapping("/account-inquiry")
    @RequirePermission(GlPerm.VIEW)
    public AccountInquiryResponse accountInquiry(
            @RequestParam long ledgerId,
            @RequestParam long fromPeriodId,
            @RequestParam long toPeriodId,
            @RequestParam(required = false) Long ccid,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) Long budgetVersionId
    ) {
        scope(ledgerId);
        long resolvedCcid;
        if (ccid != null) {
            resolvedCcid = ccid;
        } else {
            if (code == null || code.isBlank()) throw new DomainException("ccid or code is required.");
            Ledger l = ledgersRepo.findById(ledgerId).orElseThrow();
            resolvedCcid = combosRepo.findByCoaIdAndCode(l.getCoaId(), code)
                    .map(CodeCombination::getId)
                    .orElseThrow(() -> new DomainException("Account not found."));
        }
        return new AccountInquiryResponse(resolvedCcid, balanceService.inquiry(ledgerId, resolvedCcid, fromPeriodId, toPeriodId, budgetVersionId));
    }

    @GetMapping("/rollup")
    @RequirePermission(GlPerm.VIEW)
    public List<GlBalanceService.RollupNode> rollup(
            @RequestParam long ledgerId,
            @RequestParam long periodId,
            @RequestParam int segmentNum,
            @RequestParam(required = false) Long parentValueId
    ) {
        scope(ledgerId);
        return balanceService.rollup(ledgerId, periodId, segmentNum, parentValueId);
    }

    @GetMapping("/validate")
    @RequirePermission(GlPerm.VIEW)
    public GlBalanceService.Validation validate(@RequestParam long ledgerId, @RequestParam long periodId) {
        scope(ledgerId);
        return balanceService.validate(ledgerId, periodId);
    }
}
