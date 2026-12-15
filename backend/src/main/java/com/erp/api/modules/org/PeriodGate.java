package com.erp.api.modules.org;

import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Every posting in any module calls this before saving (period gatekeeping). */
@Service
public class PeriodGate {
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final LedgerPeriodStatusRepository statuses;

    public PeriodGate(LedgerRepository ledgers, AccountingPeriodRepository periods, LedgerPeriodStatusRepository statuses) {
        this.ledgers = ledgers;
        this.periods = periods;
        this.statuses = statuses;
    }

    public void ensureOpen(long ledgerId, LocalDate date) {
        Ledger ledger = ledgers.findById(ledgerId).orElse(null);
        if (ledger == null) throw new DomainException("No open GL period for " + date + ".");
        Set<Long> openPeriodIds = statuses.findByLedgerId(ledgerId).stream()
                .filter(s -> s.getStatus() == PeriodStatus.Open)
                .map(LedgerPeriodStatus::getPeriodId)
                .collect(Collectors.toSet());
        List<AccountingPeriod> calPeriods = periods.findByCalendar(ledger.getCalendarId(), null);
        boolean open = calPeriods.stream()
                .anyMatch(p -> !p.isAdjustment()
                        && !p.getStartDate().isAfter(date)
                        && !p.getEndDate().isBefore(date)
                        && openPeriodIds.contains(p.getId()));
        if (!open) throw new DomainException("No open GL period for " + date + ".");
    }

    public void ensureOpen(long ledgerId, long periodId) {
        boolean open = statuses.findByLedgerIdAndPeriodId(ledgerId, periodId)
                .map(s -> s.getStatus() == PeriodStatus.Open)
                .orElse(false);
        if (!open) throw new DomainException("The journal's GL period is not open.");
    }
}
