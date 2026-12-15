package com.erp.api.modules.ar;

import com.erp.api.modules.gl.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class ArRevaluationService {
    private final ArRevaluationRunRepository runs;
    private final ArTransactionRepository txns;
    private final ArSetupRepository setups;
    private final ExchangeRateRepository rates;
    private final AccountingPeriodRepository periods;
    private final LedgerRepository ledgers;
    private final JournalRepository journals;
    private final JournalService journalSvc;
    private final ArPeriodService arPeriods;
    private final AccessService access;

    public ArRevaluationService(
            ArRevaluationRunRepository runs, ArTransactionRepository txns, ArSetupRepository setups,
            ExchangeRateRepository rates, AccountingPeriodRepository periods, LedgerRepository ledgers,
            JournalRepository journals, JournalService journalSvc, ArPeriodService arPeriods, AccessService access
    ) {
        this.runs = runs;
        this.txns = txns;
        this.setups = setups;
        this.rates = rates;
        this.periods = periods;
        this.ledgers = ledgers;
        this.journals = journals;
        this.journalSvc = journalSvc;
        this.arPeriods = arPeriods;
        this.access = access;
    }

    public ArRevaluationRun activeRun(long ledgerId, long periodId) {
        ArRevaluationRun r = runs.findByLedgerIdAndPeriodId(ledgerId, periodId).orElse(null);
        if (r == null || r.getJournalId() == null) return null;
        Journal j = journals.findById(r.getJournalId()).orElse(null);
        return j != null && j.getReversedJournalId() == null ? r : null;
    }

    public List<Map<String, Object>> listRuns(long ledgerId) {
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        access.ensure(ArPerm.VIEW, ScopeType.LegalEntity, ledger.getLegalEntityId());

        Map<Long, String> periodNames = new HashMap<>();
        periods.findByCalendar(ledger.getCalendarId(), null).forEach(p -> periodNames.put(p.getId(), p.getName()));

        return runs.findByLedgerIdOrderByIdDesc(ledgerId).stream().map(r -> {
            Journal j = r.getJournalId() == null ? null : journals.findById(r.getJournalId()).orElse(null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("periodId", r.getPeriodId());
            m.put("periodName", periodNames.getOrDefault(r.getPeriodId(), ""));
            m.put("rateType", r.getRateType());
            m.put("periodEndDate", r.getPeriodEndDate());
            m.put("netUnrealised", r.getNetUnrealised());
            m.put("invoiceCount", r.getTransactionCount());
            m.put("journalId", r.getJournalId());
            m.put("journalNumber", j == null ? null : j.getNumber());
            m.put("journalStatus", j == null ? null : j.getStatus().name());
            m.put("reversed", j != null && j.getReversedJournalId() != null);
            m.put("createdAt", r.getCreatedAt());
            return m;
        }).toList();
    }

    @Transactional
    public ArRevaluationRun run(Ledger ledger, AccountingPeriod period, String rawRateType) {
        String rateType = rawRateType == null || rawRateType.isBlank() ? "CORPORATE" : rawRateType.trim().toUpperCase(Locale.ROOT);
        LocalDate end = period.getEndDate();

        List<ArTransaction> items = txns.findByLedgerIdAndStatusAndGlDateLessThanEqual(ledger.getId(), ArTransactionStatus.Complete, end)
                .stream()
                .filter(t -> !t.getCurrency().equalsIgnoreCase(ledger.getCurrency()) && t.getAmountDue().compareTo(BigDecimal.ZERO) != 0)
                .toList();
        if (items.isEmpty()) throw new DomainException("No open foreign-currency receivables to revalue at " + end + ".");

        Map<String, BigDecimal> endRates = new HashMap<>();
        for (ArTransaction t : items) {
            if (endRates.containsKey(t.getCurrency())) continue;
            BigDecimal rate = rates.findAll().stream()
                    .filter(r -> r.getFromCurrency().equalsIgnoreCase(t.getCurrency())
                            && r.getToCurrency().equalsIgnoreCase(ledger.getCurrency())
                            && rateType.equalsIgnoreCase(r.getRateType())
                            && !r.getRateDate().isAfter(end))
                    .max(Comparator.comparing(ExchangeRate::getRateDate))
                    .map(ExchangeRate::getRate)
                    .orElseThrow(() -> new DomainException("No " + rateType + " exchange rate " + t.getCurrency() + "->" + ledger.getCurrency() + " on or before " + end + "."));
            endRates.put(t.getCurrency(), rate);
        }

        Map<Long, BigDecimal> netByOu = new LinkedHashMap<>();
        for (ArTransaction t : items) {
            BigDecimal u = ArRules.round2(t.getAmountDue().multiply(endRates.get(t.getCurrency()).subtract(t.getRate())));
            netByOu.merge(t.getOperatingUnitId(), u, BigDecimal::add);
        }

        Map<Long, ArSetup> setupMap = new HashMap<>();
        setups.findByOperatingUnitIdIn(netByOu.keySet()).forEach(s -> setupMap.put(s.getOperatingUnitId(), s));

        List<JournalService.JournalLineInput> lines = new ArrayList<>();
        BigDecimal netTotal = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> e : netByOu.entrySet()) {
            BigDecimal net = e.getValue();
            if (net.compareTo(BigDecimal.ZERO) == 0) continue;
            netTotal = netTotal.add(net);
            ArSetup setup = setupMap.get(e.getKey());
            if (setup == null) throw new DomainException("AR setup is missing for operating unit " + e.getKey() + ".");
            if (net.compareTo(BigDecimal.ZERO) > 0) {
                lines.add(new JournalService.JournalLineInput(setup.getReceivableAccountId(), net, BigDecimal.ZERO, "AR revaluation"));
                lines.add(new JournalService.JournalLineInput(setup.getExchangeGainAccountId(), BigDecimal.ZERO, net, "AR revaluation gain"));
            } else {
                lines.add(new JournalService.JournalLineInput(setup.getExchangeLossAccountId(), net.negate(), BigDecimal.ZERO, "AR revaluation loss"));
                lines.add(new JournalService.JournalLineInput(setup.getReceivableAccountId(), BigDecimal.ZERO, net.negate(), "AR revaluation"));
            }
        }
        if (lines.isEmpty()) throw new DomainException("Open foreign-currency receivables have no net revaluation at " + end + ".");

        arPeriods.ensureOpen(ledger.getId(), end);
        Journal journal = journalSvc.createAndPost(new JournalService.JournalInput(
                ledger.getId(), "AR revaluation " + period.getName(),
                "Unrealised FX on open AR, " + rateType + " rates",
                JournalSources.RECEIVABLES, null, period.getId(), end, ledger.getCurrency(),
                null, null, true, lines, ArRules.SOURCE_MODULE,
                "REVAL:" + ledger.getId() + ":" + period.getId() + ":" + rateType
        ));

        ArRevaluationRun run = runs.findByLedgerIdAndPeriodId(ledger.getId(), period.getId()).orElseGet(() -> {
            ArRevaluationRun r = new ArRevaluationRun();
            r.setLedgerId(ledger.getId());
            r.setPeriodId(period.getId());
            return r;
        });
        run.setRateType(rateType);
        run.setPeriodEndDate(end);
        run.setJournalId(journal.getId());
        run.setNetUnrealised(netTotal);
        run.setTransactionCount(items.size());
        return runs.save(run);
    }
}
