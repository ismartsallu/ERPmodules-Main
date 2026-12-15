package com.erp.api.modules.ap;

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
public class ApRevaluationService {
    private final ApRevaluationRunRepository runs;
    private final ApInvoiceRepository invoices;
    private final ApSetupRepository setups;
    private final ExchangeRateRepository rates;
    private final AccountingPeriodRepository periods;
    private final LedgerRepository ledgers;
    private final JournalRepository journals;
    private final JournalService journalSvc;
    private final ApPeriodService apPeriods;
    private final AccessService access;

    public ApRevaluationService(
            ApRevaluationRunRepository runs,
            ApInvoiceRepository invoices,
            ApSetupRepository setups,
            ExchangeRateRepository rates,
            AccountingPeriodRepository periods,
            LedgerRepository ledgers,
            JournalRepository journals,
            JournalService journalSvc,
            ApPeriodService apPeriods,
            AccessService access
    ) {
        this.runs = runs;
        this.invoices = invoices;
        this.setups = setups;
        this.rates = rates;
        this.periods = periods;
        this.ledgers = ledgers;
        this.journals = journals;
        this.journalSvc = journalSvc;
        this.apPeriods = apPeriods;
        this.access = access;
    }

    public ApRevaluationRun activeRun(long ledgerId, long periodId) {
        List<ApRevaluationRun> candidates = runs.findByLedgerIdAndPeriodId(ledgerId, periodId);
        for (ApRevaluationRun r : candidates) {
            if (r.getJournalId() == null) continue;
            Journal j = journals.findById(r.getJournalId()).orElse(null);
            if (j != null && j.getReversedJournalId() == null) return r;
        }
        return null;
    }

    public List<Map<String, Object>> listRuns(long ledgerId) {
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        access.ensure(ApPerm.VIEW, ScopeType.LegalEntity, ledger.getLegalEntityId());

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
            m.put("invoiceCount", r.getInvoiceCount());
            m.put("journalId", r.getJournalId());
            m.put("journalNumber", j == null ? null : j.getNumber());
            m.put("journalStatus", j == null ? null : j.getStatus().name());
            m.put("reversed", j != null && j.getReversedJournalId() != null);
            m.put("createdAt", r.getCreatedAt());
            return m;
        }).toList();
    }

    @Transactional
    public ApRevaluationRun run(Ledger ledger, AccountingPeriod period, String rawRateType) {
        String rateType = rawRateType == null || rawRateType.isBlank() ? "CORPORATE" : rawRateType.trim().toUpperCase(Locale.ROOT);
        LocalDate end = period.getEndDate();

        List<ApInvoice> openFc = invoices.findByLedgerIdAndStatusAndGlDateLessThanEqual(ledger.getId(), ApInvoiceStatus.Validated, end)
                .stream()
                .filter(i -> !i.getCurrency().equalsIgnoreCase(ledger.getCurrency()))
                .filter(i -> ApRules.openBalance(i).compareTo(BigDecimal.ZERO) != 0)
                .toList();
        if (openFc.isEmpty()) throw new DomainException("No open foreign-currency AP to revalue at " + end + ".");

        Map<String, BigDecimal> endRates = new HashMap<>();
        for (ApInvoice i : openFc) {
            if (endRates.containsKey(i.getCurrency())) continue;
            BigDecimal rate = rates.findAll().stream()
                    .filter(r -> r.getFromCurrency().equalsIgnoreCase(i.getCurrency())
                            && r.getToCurrency().equalsIgnoreCase(ledger.getCurrency())
                            && rateType.equalsIgnoreCase(r.getRateType())
                            && !r.getRateDate().isAfter(end))
                    .max(Comparator.comparing(ExchangeRate::getRateDate))
                    .map(ExchangeRate::getRate)
                    .orElseThrow(() -> new DomainException("No " + rateType + " exchange rate " + i.getCurrency() + "->" + ledger.getCurrency() + " on or before " + end + "."));
            endRates.put(i.getCurrency(), rate);
        }

        record OuLiabKey(long ouId, Long liabAcctId) {}
        Map<OuLiabKey, BigDecimal> netByOu = new LinkedHashMap<>();
        for (ApInvoice i : openFc) {
            BigDecimal diff = endRates.get(i.getCurrency()).subtract(i.getRate());
            BigDecimal u = ApRules.round2(ApRules.openBalance(i).multiply(diff));
            netByOu.merge(new OuLiabKey(i.getOperatingUnitId(), i.getLiabilityAccountId()), u, BigDecimal::add);
        }

        Map<Long, ApSetup> setupMap = new HashMap<>();
        setups.findByOperatingUnitIdIn(openFc.stream().map(ApInvoice::getOperatingUnitId).distinct().toList())
                .forEach(s -> setupMap.put(s.getOperatingUnitId(), s));

        List<JournalService.JournalLineInput> lines = new ArrayList<>();
        BigDecimal netTotal = BigDecimal.ZERO;
        for (Map.Entry<OuLiabKey, BigDecimal> e : netByOu.entrySet()) {
            BigDecimal net = e.getValue();
            if (net.compareTo(BigDecimal.ZERO) == 0) continue;
            netTotal = netTotal.add(net);
            long ouId = e.getKey().ouId();
            ApSetup setup = setupMap.get(ouId);
            if (setup == null) throw new DomainException("AP setup is missing for operating unit " + ouId + ".");
            long liability = e.getKey().liabAcctId() != null ? e.getKey().liabAcctId() : setup.getLiabilityAccountId();
            if (net.compareTo(BigDecimal.ZERO) > 0) {
                lines.add(new JournalService.JournalLineInput(setup.getExchangeLossAccountId(), net, BigDecimal.ZERO, "AP revaluation loss"));
                lines.add(new JournalService.JournalLineInput(liability, BigDecimal.ZERO, net, "AP revaluation"));
            } else {
                lines.add(new JournalService.JournalLineInput(liability, net.negate(), BigDecimal.ZERO, "AP revaluation"));
                lines.add(new JournalService.JournalLineInput(setup.getExchangeGainAccountId(), BigDecimal.ZERO, net.negate(), "AP revaluation gain"));
            }
        }
        if (lines.isEmpty()) throw new DomainException("Open foreign-currency AP has no net revaluation at " + end + ".");

        apPeriods.ensureOpen(ledger, end, period);
        Journal journal = journalSvc.createAndPost(new JournalService.JournalInput(
                ledger.getId(), "AP revaluation " + period.getName(),
                "Unrealised FX on open AP, " + rateType + " rates",
                JournalSources.PAYABLES, null, period.getId(), end, ledger.getCurrency(),
                null, null, true, lines, ApRules.SOURCE_MODULE,
                "REVAL:" + ledger.getId() + ":" + period.getId() + ":" + rateType
        ));

        ApRevaluationRun run = new ApRevaluationRun();
        run.setLedgerId(ledger.getId());
        run.setPeriodId(period.getId());
        run.setRateType(rateType);
        run.setPeriodEndDate(end);
        run.setJournalId(journal.getId());
        run.setNetUnrealised(netTotal);
        run.setInvoiceCount(openFc.size());
        return runs.save(run);
    }
}
