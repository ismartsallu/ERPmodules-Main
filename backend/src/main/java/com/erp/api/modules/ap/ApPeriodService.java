package com.erp.api.modules.ap;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class ApPeriodService {
    private final ApPeriodRepository apPeriods;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final LedgerPeriodStatusRepository glStatuses;
    private final OperatingUnitRepository ous;
    private final ApInvoiceRepository invoices;
    private final ApPaymentRepository payments;
    private final PeriodGate gate;
    private final AccessService access;

    public ApPeriodService(
            ApPeriodRepository apPeriods,
            LedgerRepository ledgers,
            AccountingPeriodRepository periods,
            LedgerPeriodStatusRepository glStatuses,
            OperatingUnitRepository ous,
            ApInvoiceRepository invoices,
            ApPaymentRepository payments,
            PeriodGate gate,
            AccessService access
    ) {
        this.apPeriods = apPeriods;
        this.ledgers = ledgers;
        this.periods = periods;
        this.glStatuses = glStatuses;
        this.ous = ous;
        this.invoices = invoices;
        this.payments = payments;
        this.gate = gate;
        this.access = access;
    }

    public record ApPeriodRow(long periodId, String name, int fiscalYear, int periodNum,
                              LocalDate startDate, LocalDate endDate, String glStatus, String apStatus) {}

    public record ApBlockingDoc(String type, long id, String number, String status,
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

    public List<ApPeriodRow> rows(Ledger ledger) {
        List<AccountingPeriod> cal = periods.findByCalendar(ledger.getCalendarId(), null).stream()
                .filter(p -> !p.isAdjustment())
                .sorted(Comparator.comparingInt(AccountingPeriod::getFiscalYear).thenComparingInt(AccountingPeriod::getPeriodNum))
                .toList();
        Map<Long, PeriodStatus> gl = new HashMap<>();
        glStatuses.findByLedgerId(ledger.getId()).forEach(s -> gl.put(s.getPeriodId(), s.getStatus()));
        Map<Long, ApPeriodStatus> ap = new HashMap<>();
        apPeriods.findByLedgerId(ledger.getId()).forEach(a -> ap.put(a.getPeriodId(), a.getStatus()));

        return cal.stream().map(p -> new ApPeriodRow(
                p.getId(), p.getName(), p.getFiscalYear(), p.getPeriodNum(),
                p.getStartDate(), p.getEndDate(),
                gl.getOrDefault(p.getId(), PeriodStatus.NeverOpened).name(),
                ap.containsKey(p.getId()) ? ap.get(p.getId()).name() : "NeverOpened"
        )).toList();
    }

    public ApPeriodRow one(Ledger ledger, long periodId) {
        return rows(ledger).stream().filter(r -> r.periodId() == periodId).findFirst()
                .orElseThrow(() -> new DomainException("AP period not found."));
    }

    public long resolveOpenPeriodId(Ledger ledger, LocalDate date) {
        AccountingPeriod period = periods.findByCalendar(ledger.getCalendarId(), null).stream()
                .filter(p -> !p.isAdjustment() && !p.getStartDate().isAfter(date) && !p.getEndDate().isBefore(date))
                .findFirst()
                .orElseThrow(() -> new DomainException("No accounting period covers " + date + "."));
        ensureOpen(ledger, date, period);
        gate.ensureOpen(ledger.getId(), date);
        return period.getId();
    }

    public void ensureOpen(Ledger ledger, LocalDate date, AccountingPeriod period) {
        if (!apPeriods.existsByLedgerId(ledger.getId())) {
            gate.ensureOpen(ledger.getId(), date);
            return;
        }
        boolean open = apPeriods.existsByLedgerIdAndPeriodIdAndStatus(ledger.getId(), period.getId(), ApPeriodStatus.Open);
        if (!open) {
            throw new DomainException("AP period " + period.getName() + " is not open for " + date + ".");
        }
    }

    public List<ApBlockingDoc> blocking(long ledgerId, LocalDate start, LocalDate end, Collection<Long> ouFilter) {
        List<Long> ledgerOus = ous.findAll().stream()
                .filter(o -> Objects.equals(o.getLedgerId(), ledgerId))
                .filter(o -> ouFilter == null || ouFilter.contains(o.getId()))
                .map(OperatingUnit::getId)
                .toList();
        if (ledgerOus.isEmpty()) return List.of();
        Set<Long> ouSet = new HashSet<>(ledgerOus);

        List<ApBlockingDoc> out = new ArrayList<>();
        invoices.findAll().stream()
                .filter(i -> i.getLedgerId() == ledgerId
                        && ouSet.contains(i.getOperatingUnitId())
                        && !i.getGlDate().isBefore(start) && !i.getGlDate().isAfter(end)
                        && (i.getStatus() == ApInvoiceStatus.Draft
                                || (i.getStatus() == ApInvoiceStatus.Validated && i.getGlJournalId() == null)))
                .sorted(Comparator.comparing(ApInvoice::getGlDate).thenComparing(ApInvoice::getNumber))
                .limit(500)
                .forEach(i -> out.add(new ApBlockingDoc(
                        "Invoice", i.getId(), i.getNumber(), i.getStatus().name(), i.getGlDate(),
                        i.getStatus() == ApInvoiceStatus.Draft ? "Draft invoice" : "Validated, not accounted",
                        i.getOperatingUnitId())));

        payments.findByOperatingUnitIdInOrderByPaymentDateDescIdDesc(ouSet).stream()
                .filter(p -> !p.getPaymentDate().isBefore(start) && !p.getPaymentDate().isAfter(end)
                        && p.getStatus() == ApPaymentDocStatus.Created && p.getGlJournalId() == null)
                .sorted(Comparator.comparing(ApPayment::getPaymentDate).thenComparing(ApPayment::getNumber))
                .limit(500)
                .forEach(p -> out.add(new ApBlockingDoc(
                        "Payment", p.getId(), p.getNumber(), p.getStatus().name(), p.getPaymentDate(),
                        "Payment not accounted", p.getOperatingUnitId())));
        return out;
    }

    @Transactional
    public ApPeriodRow openPeriod(long ledgerId, long periodId) {
        LedgerAndPeriod lp = resolve(ledgerId, periodId);
        access.ensure(ApPerm.PERIOD_CLOSE, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        boolean permClosed = glStatuses.findByLedgerIdAndPeriodId(ledgerId, periodId)
                .map(s -> s.getStatus() == PeriodStatus.PermanentlyClosed).orElse(false);
        if (permClosed) throw new DomainException("GL period " + lp.period().getName() + " is permanently closed.");

        ApPeriodId id = new ApPeriodId(ledgerId, periodId);
        ApPeriod row = apPeriods.findById(id).orElse(null);
        if (row != null && row.getStatus() == ApPeriodStatus.Open) {
            throw new DomainException("AP period " + lp.period().getName() + " is already open.");
        }
        if (row == null) {
            row = new ApPeriod();
            row.setLedgerId(ledgerId);
            row.setPeriodId(periodId);
        }
        row.setStatus(ApPeriodStatus.Open);
        apPeriods.save(row);
        return one(lp.ledger(), periodId);
    }

    @Transactional
    public ApPeriodRow closePeriod(long ledgerId, long periodId) {
        LedgerAndPeriod lp = resolve(ledgerId, periodId);
        access.ensure(ApPerm.PERIOD_CLOSE, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        ApPeriod row = apPeriods.findById(new ApPeriodId(ledgerId, periodId)).orElse(null);
        if (row == null || row.getStatus() != ApPeriodStatus.Open) {
            throw new DomainException("AP period " + lp.period().getName() + " is not open.");
        }
        row.setStatus(ApPeriodStatus.Closed);
        apPeriods.save(row);
        return one(lp.ledger(), periodId);
    }
}
