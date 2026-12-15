package com.erp.api.modules.org;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class CalendarHelper {
    private CalendarHelper() {}

    private static final DateTimeFormatter MMM_YYYY = DateTimeFormatter.ofPattern("MMM-yyyy", Locale.ENGLISH);

    private static final Map<PeriodStatus, Set<PeriodStatus>> MOVES = Map.of(
            PeriodStatus.NeverOpened, Set.of(PeriodStatus.FutureEntry, PeriodStatus.Open),
            PeriodStatus.FutureEntry, Set.of(PeriodStatus.Open),
            PeriodStatus.Open, Set.of(PeriodStatus.Closed),
            PeriodStatus.Closed, Set.of(PeriodStatus.Open, PeriodStatus.PermanentlyClosed),
            PeriodStatus.PermanentlyClosed, Set.of()
    );

    public static boolean canMove(PeriodStatus from, PeriodStatus to) {
        return MOVES.getOrDefault(from, Set.of()).contains(to);
    }

    public static List<AccountingPeriod> generate(FiscalCalendar cal, int fiscalYear, boolean adjustment) {
        LocalDate start = LocalDate.of(cal.getStartMonth() == 1 ? fiscalYear : fiscalYear - 1, cal.getStartMonth(), 1);
        List<AccountingPeriod> periods = new ArrayList<>();
        for (int n = 0; n < 12; n++) {
            LocalDate s = start.plusMonths(n);
            AccountingPeriod p = new AccountingPeriod();
            p.setCalendarId(cal.getId());
            p.setFiscalYear(fiscalYear);
            p.setPeriodNum(n + 1);
            p.setName(s.format(MMM_YYYY).toUpperCase(Locale.ROOT));
            p.setStartDate(s);
            p.setEndDate(s.plusMonths(1).minusDays(1));
            p.setAdjustment(false);
            periods.add(p);
        }
        if (adjustment) {
            LocalDate end = periods.get(periods.size() - 1).getEndDate();
            AccountingPeriod adj = new AccountingPeriod();
            adj.setCalendarId(cal.getId());
            adj.setFiscalYear(fiscalYear);
            adj.setPeriodNum(13);
            adj.setName("ADJ-" + fiscalYear);
            adj.setStartDate(end);
            adj.setEndDate(end);
            adj.setAdjustment(true);
            periods.add(adj);
        }
        return periods;
    }
}
