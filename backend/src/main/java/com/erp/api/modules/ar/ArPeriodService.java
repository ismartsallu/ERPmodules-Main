package com.erp.api.modules.ar;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class ArPeriodService {
    private final ArPeriodRepository arPeriods;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final LedgerPeriodStatusRepository glStatuses;
    private final ArTransactionRepository transactions;
    private final PeriodGate gate;
    private final AccessService access;

    public ArPeriodService(
            ArPeriodRepository arPeriods,
            LedgerRepository ledgers,
            AccountingPeriodRepository periods,
            LedgerPeriodStatusRepository glStatuses,
            ArTransactionRepository transactions,
            PeriodGate gate,
            AccessService access
    ) {
        this.arPeriods = arPeriods;
        this.ledgers = ledgers;
        this.periods = periods;
        this.glStatuses = glStatuses;
        this.transactions = transactions;
        this.gate = gate;
        this.access = access;
    }

    public record ArPeriodRow(long periodId, String name, int fiscalYear, int periodNum,
                              LocalDate startDate, LocalDate endDate, String glStatus, String arStatus) {}

    public record ArBlockingDoc(String type, long id, String number, String status,
                                LocalDate glDate, String reason, long operatingUnitId) {}

    public record LedgerAndPeriod(Ledger ledger, AccountingPeriod period) {}

    public LedgerAndPeriod resolve(long ledgerId, long periodId) {
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        AccountingPeriod period = periods.findById(periodId).orElse(null);
        if (period == null || !Objects.equals(period.getCalendarId(), ledger.getCalendarId()) || period.isAdjustment()) {
            throw new DomainException("Period is not a regular period of this ledger's calendar.");
        }
        return new LedgerAndPeriod(ledger, period);
    }

    public List<ArPeriodRow> rows(Ledger ledger) {
        List<AccountingPeriod> cal = periods.findByCalendar(ledger.getCalendarId(), null).stream()
                .filter(p -> !p.isAdjustment())
                .sorted(Comparator.comparingInt(AccountingPeriod::getFiscalYear).thenComparingInt(AccountingPeriod::getPeriodNum))
                .toList();
        Map<Long, PeriodStatus> gl = new HashMap<>();
        glStatuses.findByLedgerId(ledger.getId()).forEach(s -> gl.put(s.getPeriodId(), s.getStatus()));
        Map<Long, ArPeriodStatus> ar = new HashMap<>();
        arPeriods.findByLedgerId(ledger.getId()).forEach(a -> ar.put(a.getPeriodId(), a.getStatus()));

        return cal.stream().map(p -> new ArPeriodRow(
                p.getId(), p.getName(), p.getFiscalYear(), p.getPeriodNum(),
                p.getStartDate(), p.getEndDate(),
                gl.getOrDefault(p.getId(), PeriodStatus.NeverOpened).name(),
                ar.containsKey(p.getId()) ? ar.get(p.getId()).name() : "NeverOpened"
        )).toList();
    }

    public ArPeriodRow one(Ledger ledger, long periodId) {
        return rows(ledger).stream().filter(r -> r.periodId() == periodId).findFirst()
                .orElseThrow(() -> new DomainException("AR period not found."));
    }

    public void ensureOpen(long ledgerId, LocalDate date) {
        if (!arPeriods.existsByLedgerId(ledgerId)) {
            gate.ensureOpen(ledgerId, date);
            return;
        }
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        AccountingPeriod period = periods.findByCalendar(ledger.getCalendarId(), null).stream()
                .filter(p -> !p.isAdjustment() && !p.getStartDate().isAfter(date) && !p.getEndDate().isBefore(date))
                .findFirst()
                .orElseThrow(() -> new DomainException("No accounting period covers " + date + "."));
        boolean open = arPeriods.existsByLedgerIdAndPeriodIdAndStatus(ledgerId, period.getId(), ArPeriodStatus.Open);
        if (!open) {
            throw new DomainException("AR period " + period.getName() + " is not open for " + date + ".");
        }
        gate.ensureOpen(ledgerId, date);
    }

    public long resolveOpenPeriodId(Ledger ledger, LocalDate date) {
        AccountingPeriod period = periods.findByCalendar(ledger.getCalendarId(), null).stream()
                .filter(p -> !p.isAdjustment() && !p.getStartDate().isAfter(date) && !p.getEndDate().isBefore(date))
                .findFirst()
                .orElseThrow(() -> new DomainException("No accounting period covers " + date + "."));
        ensureOpen(ledger.getId(), date);
        return period.getId();
    }

    public List<ArBlockingDoc> blocking(long ledgerId, LocalDate start, LocalDate end) {
        return transactions.findByLedgerIdAndStatusAndGlDateBetween(ledgerId, ArTransactionStatus.Draft, start, end)
                .stream()
                .sorted(Comparator.comparing(ArTransaction::getGlDate).thenComparing(ArTransaction::getNumber))
                .limit(500)
                .map(t -> new ArBlockingDoc("Transaction", t.getId(), t.getNumber(), "Draft",
                        t.getGlDate(), "Draft transaction", t.getOperatingUnitId()))
                .toList();
    }

    @Transactional
    public ArPeriodRow openPeriod(long ledgerId, long periodId) {
        LedgerAndPeriod lp = resolve(ledgerId, periodId);
        access.ensure(ArPerm.PERIOD_CLOSE, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        boolean permClosed = glStatuses.findByLedgerIdAndPeriodId(ledgerId, periodId)
                .map(s -> s.getStatus() == PeriodStatus.PermanentlyClosed).orElse(false);
        if (permClosed) throw new DomainException("GL period " + lp.period().getName() + " is permanently closed.");

        ArPeriodId id = new ArPeriodId(ledgerId, periodId);
        ArPeriod row = arPeriods.findById(id).orElse(null);
        if (row != null && row.getStatus() == ArPeriodStatus.Open) {
            throw new DomainException("AR period " + lp.period().getName() + " is already open.");
        }
        if (row == null) {
            row = new ArPeriod();
            row.setLedgerId(ledgerId);
            row.setPeriodId(periodId);
        }
        row.setStatus(ArPeriodStatus.Open);
        arPeriods.save(row);
        return one(lp.ledger(), periodId);
    }

    @Transactional
    public ArPeriodRow closePeriod(long ledgerId, long periodId) {
        LedgerAndPeriod lp = resolve(ledgerId, periodId);
        access.ensure(ArPerm.PERIOD_CLOSE, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        ArPeriod row = arPeriods.findById(new ArPeriodId(ledgerId, periodId)).orElse(null);
        if (row == null || row.getStatus() != ArPeriodStatus.Open) {
            throw new DomainException("AR period " + lp.period().getName() + " is not open.");
        }
        row.setStatus(ArPeriodStatus.Closed);
        arPeriods.save(row);
        return one(lp.ledger(), periodId);
    }
}
