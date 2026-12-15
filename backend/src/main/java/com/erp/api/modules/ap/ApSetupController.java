package com.erp.api.modules.ap;

import com.erp.api.modules.gl.CodeCombination;
import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api/ap")
public class ApSetupController {
    private final ApSetupRepository setups;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final CodeCombinationRepository combos;
    private final ApPeriodService apPeriods;
    private final ApRevaluationService revalSvc;
    private final AccessService access;

    public ApSetupController(
            ApSetupRepository setups, OperatingUnitRepository ous,
            LedgerRepository ledgers, CodeCombinationRepository combos,
            ApPeriodService apPeriods, ApRevaluationService revalSvc,
            AccessService access
    ) {
        this.setups = setups;
        this.ous = ous;
        this.ledgers = ledgers;
        this.combos = combos;
        this.apPeriods = apPeriods;
        this.revalSvc = revalSvc;
        this.access = access;
    }

    public record ApSetupInput(
            long liabilityAccountId, long prepaymentAccountId, long priceVarianceAccountId,
            long discountTakenAccountId, long exchangeGainAccountId, long exchangeLossAccountId,
            BigDecimal qtyTolerancePercent, BigDecimal priceTolerancePercent,
            BigDecimal amountToleranceAbs, BigDecimal invoiceApprovalThreshold
    ) {}

    public record RevalInput(long ledgerId, long periodId, String rateType) {}

    @GetMapping("/setups/{ouId}")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> getSetup(@PathVariable long ouId) {
        access.ensure(ApPerm.VIEW, ScopeType.OperatingUnit, ouId);
        ApSetup s = setups.findByOperatingUnitId(ouId).orElse(null);
        if (s == null) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("exists", false);
            m.put("operatingUnitId", ouId);
            m.put("liabilityAccountId", 0);
            m.put("prepaymentAccountId", 0);
            m.put("priceVarianceAccountId", 0);
            m.put("discountTakenAccountId", 0);
            m.put("exchangeGainAccountId", 0);
            m.put("exchangeLossAccountId", 0);
            m.put("qtyTolerancePercent", BigDecimal.valueOf(5));
            m.put("priceTolerancePercent", BigDecimal.valueOf(5));
            m.put("amountToleranceAbs", BigDecimal.valueOf(100));
            m.put("invoiceApprovalThreshold", null);
            m.put("accountCodes", Map.of());
            return m;
        }
        Set<Long> ids = Set.of(
                s.getLiabilityAccountId(), s.getPrepaymentAccountId(), s.getPriceVarianceAccountId(),
                s.getDiscountTakenAccountId(), s.getExchangeGainAccountId(), s.getExchangeLossAccountId());
        Map<Long, String> codes = new HashMap<>();
        combos.findByIdIn(ids).forEach(c -> codes.put(c.getId(), c.getCode()));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("exists", true);
        m.put("operatingUnitId", s.getOperatingUnitId());
        m.put("liabilityAccountId", s.getLiabilityAccountId());
        m.put("prepaymentAccountId", s.getPrepaymentAccountId());
        m.put("priceVarianceAccountId", s.getPriceVarianceAccountId());
        m.put("discountTakenAccountId", s.getDiscountTakenAccountId());
        m.put("exchangeGainAccountId", s.getExchangeGainAccountId());
        m.put("exchangeLossAccountId", s.getExchangeLossAccountId());
        m.put("qtyTolerancePercent", s.getQtyTolerancePercent());
        m.put("priceTolerancePercent", s.getPriceTolerancePercent());
        m.put("amountToleranceAbs", s.getAmountToleranceAbs());
        m.put("invoiceApprovalThreshold", s.getInvoiceApprovalThreshold());
        m.put("accountCodes", codes);
        return m;
    }

    @PutMapping("/setups/{ouId}")
    @RequirePermission(ApPerm.SETUP)
    public Map<String, Object> saveSetup(@PathVariable long ouId, @RequestBody ApSetupInput i) {
        access.ensure(ApPerm.SETUP, ScopeType.OperatingUnit, ouId);
        OperatingUnit ou = ous.findById(ouId).orElseThrow(() -> new DomainException("Operating unit not found."));
        Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
        for (long ccId : new long[]{i.liabilityAccountId(), i.prepaymentAccountId(), i.priceVarianceAccountId(),
                i.discountTakenAccountId(), i.exchangeGainAccountId(), i.exchangeLossAccountId()}) {
            CodeCombination cc = combos.findById(ccId)
                    .filter(c -> Objects.equals(c.getCoaId(), ledger.getCoaId()) && c.isEnabled() && c.isAllowPosting())
                    .orElseThrow(() -> new DomainException("Account " + ccId + " is not a postable account in ledger " + ledger.getName() + "."));
        }
        ApSetup s = setups.findByOperatingUnitId(ouId).orElseGet(() -> {
            ApSetup n = new ApSetup();
            n.setOperatingUnitId(ouId);
            return n;
        });
        s.setLiabilityAccountId(i.liabilityAccountId());
        s.setPrepaymentAccountId(i.prepaymentAccountId());
        s.setPriceVarianceAccountId(i.priceVarianceAccountId());
        s.setDiscountTakenAccountId(i.discountTakenAccountId());
        s.setExchangeGainAccountId(i.exchangeGainAccountId());
        s.setExchangeLossAccountId(i.exchangeLossAccountId());
        s.setQtyTolerancePercent(i.qtyTolerancePercent() == null ? BigDecimal.valueOf(5) : i.qtyTolerancePercent());
        s.setPriceTolerancePercent(i.priceTolerancePercent() == null ? BigDecimal.valueOf(5) : i.priceTolerancePercent());
        s.setAmountToleranceAbs(i.amountToleranceAbs() == null ? BigDecimal.valueOf(100) : i.amountToleranceAbs());
        s.setInvoiceApprovalThreshold(i.invoiceApprovalThreshold());
        setups.save(s);
        return getSetup(ouId);
    }

    @GetMapping("/accounts")
    @RequirePermission(ApPerm.VIEW)
    public List<Map<String, Object>> listAccounts(@RequestParam long ouId, @RequestParam(required = false) String q) {
        access.ensure(ApPerm.VIEW, ScopeType.OperatingUnit, ouId);
        OperatingUnit ou = ous.findById(ouId).orElseThrow(() -> new DomainException("Operating unit not found."));
        Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
        if (ledger.getCoaId() == null) return List.of();
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        return combos.findByCoaIdOrderByCodeAsc(ledger.getCoaId()).stream()
                .filter(c -> c.isEnabled() && c.isAllowPosting())
                .filter(c -> needle.isEmpty() || c.getCode().toLowerCase(Locale.ROOT).contains(needle))
                .limit(200)
                .map(c -> Map.<String, Object>of("id", c.getId(), "code", c.getCode(), "accountType", c.getAccountType().name()))
                .toList();
    }

    @GetMapping("/periods")
    @RequirePermission(ApPerm.VIEW)
    public List<ApPeriodService.ApPeriodRow> listPeriods(@RequestParam long ledgerId) {
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        access.ensure(ApPerm.VIEW, ScopeType.LegalEntity, ledger.getLegalEntityId());
        return apPeriods.rows(ledger);
    }

    @PostMapping("/periods/{ledgerId}/{periodId}/open")
    @RequirePermission(ApPerm.PERIOD_CLOSE)
    public ApPeriodService.ApPeriodRow openPeriod(@PathVariable long ledgerId, @PathVariable long periodId) {
        return apPeriods.openPeriod(ledgerId, periodId);
    }

    @PostMapping("/periods/{ledgerId}/{periodId}/close")
    @RequirePermission(ApPerm.PERIOD_CLOSE)
    public ResponseEntity<Object> closePeriod(@PathVariable long ledgerId, @PathVariable long periodId) {
        ApPeriodService.LedgerAndPeriod lp = apPeriods.resolve(ledgerId, periodId);
        access.ensure(ApPerm.PERIOD_CLOSE, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        List<ApPeriodService.ApBlockingDoc> blocking = apPeriods.blocking(
                ledgerId, lp.period().getStartDate(), lp.period().getEndDate(), null);
        if (!blocking.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                    "title", "AP period " + lp.period().getName() + " cannot be closed: " + blocking.size() + " document(s) block it.",
                    "blocking", blocking
            ));
        }
        return ResponseEntity.ok(apPeriods.closePeriod(ledgerId, periodId));
    }

    @GetMapping("/revaluation")
    @RequirePermission(ApPerm.VIEW)
    public List<Map<String, Object>> listReval(@RequestParam long ledgerId) {
        return revalSvc.listRuns(ledgerId);
    }

    @PostMapping("/revaluation")
    @RequirePermission(ApPerm.PERIOD_CLOSE)
    public ResponseEntity<Object> runReval(@RequestBody RevalInput i) {
        ApPeriodService.LedgerAndPeriod lp = apPeriods.resolve(i.ledgerId(), i.periodId());
        access.ensure(ApPerm.PERIOD_CLOSE, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        ApRevaluationRun active = revalSvc.activeRun(i.ledgerId(), i.periodId());
        if (active != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "title", lp.period().getName() + " is already revalued (run " + active.getId() + "). Reverse its journal to run it again."
            ));
        }
        return ResponseEntity.ok(revalSvc.run(lp.ledger(), lp.period(), i.rateType()));
    }
}
