package com.erp.api.modules.ar;

import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.po.PaymentTermRepository;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/ar")
public class ArSetupController {
    private final ArSetupRepository setups;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final CodeCombinationRepository combos;
    private final PaymentTermRepository terms;
    private final ArPeriodService arPeriods;
    private final ArRevaluationService revalSvc;
    private final ArOpenService openSvc;
    private final AccessService access;

    public ArSetupController(
            ArSetupRepository setups,
            OperatingUnitRepository ous,
            LedgerRepository ledgers,
            CodeCombinationRepository combos,
            PaymentTermRepository terms,
            ArPeriodService arPeriods,
            ArRevaluationService revalSvc,
            ArOpenService openSvc,
            AccessService access
    ) {
        this.setups = setups;
        this.ous = ous;
        this.ledgers = ledgers;
        this.combos = combos;
        this.terms = terms;
        this.arPeriods = arPeriods;
        this.revalSvc = revalSvc;
        this.openSvc = openSvc;
        this.access = access;
    }

    public record ArSetupInput(
            long receivableAccountId, long revenueAccountId, long freightRevenueAccountId,
            long unappliedAccountId, long writeOffAccountId,
            long exchangeGainAccountId, long exchangeLossAccountId,
            Long defaultPaymentTermId, BigDecimal writeOffApprovalLimit,
            BigDecimal smallBalanceLimit, Boolean creditCheckEnabled
    ) {}

    public record RevalInput(long ledgerId, long periodId, String rateType) {}

    @GetMapping("/setup/{ouId}")
    @RequirePermission(ArPerm.SETUP)
    public Map<String, Object> getSetup(@PathVariable long ouId) {
        access.ensure(ArPerm.SETUP, ScopeType.OperatingUnit, ouId);
        if (!ous.existsById(ouId)) throw new DomainException("Operating unit not found.");
        ArSetup s = setups.findByOperatingUnitId(ouId).orElse(null);
        if (s == null) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("exists", false);
            m.put("operatingUnitId", ouId);
            m.put("receivableAccountId", 0L);
            m.put("revenueAccountId", 0L);
            m.put("freightRevenueAccountId", 0L);
            m.put("unappliedAccountId", 0L);
            m.put("writeOffAccountId", 0L);
            m.put("exchangeGainAccountId", 0L);
            m.put("exchangeLossAccountId", 0L);
            m.put("defaultPaymentTermId", null);
            m.put("writeOffApprovalLimit", BigDecimal.ZERO);
            m.put("smallBalanceLimit", BigDecimal.ZERO);
            m.put("creditCheckEnabled", true);
            m.put("accountCodes", Map.of());
            return m;
        }
        Set<Long> ids = Set.of(
                s.getReceivableAccountId(), s.getRevenueAccountId(), s.getFreightRevenueAccountId(),
                s.getUnappliedAccountId(), s.getWriteOffAccountId(), s.getExchangeGainAccountId(),
                s.getExchangeLossAccountId()
        );
        Map<Long, String> codes = new HashMap<>();
        combos.findByIdIn(ids).forEach(c -> codes.put(c.getId(), c.getCode()));

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("exists", true);
        m.put("operatingUnitId", s.getOperatingUnitId());
        m.put("receivableAccountId", s.getReceivableAccountId());
        m.put("revenueAccountId", s.getRevenueAccountId());
        m.put("freightRevenueAccountId", s.getFreightRevenueAccountId());
        m.put("unappliedAccountId", s.getUnappliedAccountId());
        m.put("writeOffAccountId", s.getWriteOffAccountId());
        m.put("exchangeGainAccountId", s.getExchangeGainAccountId());
        m.put("exchangeLossAccountId", s.getExchangeLossAccountId());
        m.put("defaultPaymentTermId", s.getDefaultPaymentTermId());
        m.put("writeOffApprovalLimit", s.getWriteOffApprovalLimit());
        m.put("smallBalanceLimit", s.getSmallBalanceLimit());
        m.put("creditCheckEnabled", s.isCreditCheckEnabled());
        m.put("accountCodes", codes);
        return m;
    }

    @PutMapping("/setup/{ouId}")
    @RequirePermission(ArPerm.SETUP)
    public ArSetup saveSetup(@PathVariable long ouId, @RequestBody ArSetupInput i) {
        access.ensure(ArPerm.SETUP, ScopeType.OperatingUnit, ouId);
        OperatingUnit ou = ous.findById(ouId).orElseThrow(() -> new DomainException("Operating unit not found."));
        Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
        if (ledger.getCoaId() == null) throw new DomainException("The operating unit's ledger has no chart of accounts.");

        Set<Long> ids = Set.of(
                i.receivableAccountId(), i.revenueAccountId(), i.freightRevenueAccountId(),
                i.unappliedAccountId(), i.writeOffAccountId(), i.exchangeGainAccountId(),
                i.exchangeLossAccountId()
        );
        long validCount = combos.findByIdIn(ids).stream()
                .filter(c -> Objects.equals(c.getCoaId(), ledger.getCoaId()) && c.isEnabled() && c.isAllowPosting())
                .count();
        if (validCount != ids.size()) {
            throw new DomainException("Every account must be an enabled, postable account of the operating unit's chart of accounts.");
        }
        if (i.defaultPaymentTermId() != null && !terms.existsById(i.defaultPaymentTermId())) {
            throw new DomainException("Payment term not found.");
        }

        ArSetup s = setups.findByOperatingUnitId(ouId).orElseGet(() -> {
            ArSetup n = new ArSetup();
            n.setOperatingUnitId(ouId);
            return n;
        });
        s.setReceivableAccountId(i.receivableAccountId());
        s.setRevenueAccountId(i.revenueAccountId());
        s.setFreightRevenueAccountId(i.freightRevenueAccountId());
        s.setUnappliedAccountId(i.unappliedAccountId());
        s.setWriteOffAccountId(i.writeOffAccountId());
        s.setExchangeGainAccountId(i.exchangeGainAccountId());
        s.setExchangeLossAccountId(i.exchangeLossAccountId());
        s.setDefaultPaymentTermId(i.defaultPaymentTermId());
        s.setWriteOffApprovalLimit(i.writeOffApprovalLimit() == null ? BigDecimal.ZERO : i.writeOffApprovalLimit());
        s.setSmallBalanceLimit(i.smallBalanceLimit() == null ? BigDecimal.ZERO : i.smallBalanceLimit());
        s.setCreditCheckEnabled(i.creditCheckEnabled() == null || i.creditCheckEnabled());
        return setups.save(s);
    }

    @GetMapping("/periods")
    @RequirePermission(ArPerm.VIEW)
    public List<ArPeriodService.ArPeriodRow> listPeriods(@RequestParam long ledgerId) {
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        access.ensure(ArPerm.VIEW, ScopeType.LegalEntity, ledger.getLegalEntityId());
        return arPeriods.rows(ledger);
    }

    @PostMapping("/periods/{ledgerId}/{periodId}/open")
    @RequirePermission(ArPerm.PERIOD_CLOSE)
    public ArPeriodService.ArPeriodRow openPeriod(@PathVariable long ledgerId, @PathVariable long periodId) {
        return arPeriods.openPeriod(ledgerId, periodId);
    }

    @PostMapping("/periods/{ledgerId}/{periodId}/close")
    @RequirePermission(ArPerm.PERIOD_CLOSE)
    public ResponseEntity<Object> closePeriod(@PathVariable long ledgerId, @PathVariable long periodId) {
        ArPeriodService.LedgerAndPeriod lp = arPeriods.resolve(ledgerId, periodId);
        access.ensure(ArPerm.PERIOD_CLOSE, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        List<ArPeriodService.ArBlockingDoc> blocking = arPeriods.blocking(
                ledgerId, lp.period().getStartDate(), lp.period().getEndDate());
        if (!blocking.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                    "title", "AR period " + lp.period().getName() + " cannot be closed: "
                            + blocking.size() + " draft transaction(s) block it.",
                    "blocking", blocking
            ));
        }
        return ResponseEntity.ok(arPeriods.closePeriod(ledgerId, periodId));
    }

    @GetMapping("/revaluation")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> listReval(@RequestParam long ledgerId) {
        return revalSvc.listRuns(ledgerId);
    }

    @PostMapping("/revaluation")
    @RequirePermission(ArPerm.PERIOD_CLOSE)
    public ResponseEntity<Object> runReval(@RequestBody RevalInput i) {
        ArPeriodService.LedgerAndPeriod lp = arPeriods.resolve(i.ledgerId(), i.periodId());
        access.ensure(ArPerm.PERIOD_CLOSE, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        ArRevaluationRun active = revalSvc.activeRun(i.ledgerId(), i.periodId());
        if (active != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "title", lp.period().getName() + " is already revalued (run " + active.getId()
                            + "). Reverse its journal to run it again."
            ));
        }
        return ResponseEntity.ok(revalSvc.run(lp.ledger(), lp.period(), i.rateType()));
    }

    @GetMapping("/reconciliation")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> reconciliation(@RequestParam long ledgerId, @RequestParam long periodId) {
        return openSvc.reconcile(ledgerId, periodId);
    }

    @GetMapping("/periods/{ledgerId}/{periodId}/close-checks")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> closeChecks(@PathVariable long ledgerId, @PathVariable long periodId) {
        return openSvc.closeChecks(ledgerId, periodId);
    }

    @GetMapping("/analytics")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> analytics(@RequestParam(required = false) Long ouId,
                                         @RequestParam(required = false) LocalDate asOf) {
        return openSvc.analytics(ouId, asOf);
    }

    @GetMapping("/analytics/summary")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> summary(@RequestParam(required = false) Long ouId,
                                       @RequestParam(required = false) LocalDate asOf) {
        return openSvc.summary(ouId, asOf);
    }
}
