package com.erp.api.modules.gl;

import com.erp.api.modules.org.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class FundsCheckService {
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final BudgetControlRepository controls;
    private final CodeCombinationRepository combos;
    private final CoaSegmentRepository segments;
    private final GlBalanceRepository balances;

    public FundsCheckService(
            LedgerRepository ledgers,
            AccountingPeriodRepository periods,
            BudgetControlRepository controls,
            CodeCombinationRepository combos,
            CoaSegmentRepository segments,
            GlBalanceRepository balances
    ) {
        this.ledgers = ledgers;
        this.periods = periods;
        this.controls = controls;
        this.combos = combos;
        this.segments = segments;
        this.balances = balances;
    }

    public record FundsLine(
            long codeCombinationId, String code, Long controlId,
            BudgetControlType controlType, BudgetTimeBasis timeBasis,
            BigDecimal budget, BigDecimal encumbrance, BigDecimal actual,
            BigDecimal requested, BigDecimal available, boolean passed
    ) {}

    public record FundsResult(String result, List<FundsLine> lines) {}
    public record Triple(BigDecimal budget, BigDecimal encumbrance, BigDecimal actual) {}

    public AccountingPeriod periodFor(long ledgerId, LocalDate date) {
        Ledger l = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        return periods.findByCalendar(l.getCalendarId(), null).stream()
                .filter(p -> !p.isAdjustment() && !p.getStartDate().isAfter(date) && !p.getEndDate().isBefore(date))
                .findFirst()
                .orElseThrow(() -> new DomainException("No accounting period covers " + date + "."));
    }

    public Map<Long, BudgetControl> resolve(long ledgerId, Collection<Long> ccids) {
        List<Long> ids = ccids.stream().distinct().toList();
        List<BudgetControl> ctrls = controls.findByLedgerId(ledgerId);
        Map<Long, CodeCombination> ccMap = new HashMap<>();
        if (!ids.isEmpty()) combos.findByIdIn(ids).forEach(c -> ccMap.put(c.getId(), c));
        Long coaId = ledgers.findById(ledgerId).map(Ledger::getCoaId).orElse(null);
        Integer ccSegNum = coaId == null ? null : segments.findByCoaIdOrderBySegmentNumAsc(coaId).stream()
                .filter(s -> s.getQualifier() == SegmentQualifier.CostCenter)
                .map(CoaSegment::getSegmentNum)
                .findFirst().orElse(null);

        Map<Long, BudgetControl> result = new HashMap<>();
        for (long id : ids) {
            CodeCombination cc = ccMap.get(id);
            if (cc == null) throw new DomainException("Account " + id + " not found.");
            BudgetControl match = ctrls.stream()
                    .filter(c -> c.getCodeCombinationId() == null || c.getCodeCombinationId() == id)
                    .filter(c -> c.getCodePrefix() == null || cc.getCode().startsWith(c.getCodePrefix()))
                    .filter(c -> c.getCostCenterValue() == null || (ccSegNum != null
                            && cc.getSegments().size() >= ccSegNum
                            && cc.getSegments().get(ccSegNum - 1).equals(c.getCostCenterValue())))
                    .sorted(Comparator
                            .<BudgetControl>comparingInt(c -> (c.getCodeCombinationId() == null ? 0 : 100_000)
                                    + (c.getCostCenterValue() == null ? 0 : 50_000)
                                    + (c.getCodePrefix() != null ? c.getCodePrefix().length() : 0))
                            .reversed()
                            .thenComparingLong(BudgetControl::getId))
                    .findFirst().orElse(null);
            result.put(id, match);
        }
        return result;
    }

    public Triple amounts(long ledgerId, long versionId, long ccid, AccountingPeriod p, BudgetTimeBasis basis) {
        List<AccountingPeriod> cal = periods.findByCalendar(p.getCalendarId(), p.getFiscalYear());
        Set<Long> periodIds = new HashSet<>();
        for (AccountingPeriod x : cal) {
            if (basis == BudgetTimeBasis.Period && x.getId() != p.getId()) continue;
            if (basis == BudgetTimeBasis.YearToDate && x.getPeriodNum() > p.getPeriodNum()) continue;
            periodIds.add(x.getId());
        }
        BigDecimal bud = BigDecimal.ZERO, enc = BigDecimal.ZERO, act = BigDecimal.ZERO;
        for (GlBalance b : balances.findByLedgerIdAndCodeCombinationId(ledgerId, ccid)) {
            if (!periodIds.contains(b.getPeriodId())) continue;
            BigDecimal net = b.getPeriodDr().subtract(b.getPeriodCr());
            if (b.getBalanceType() == BalanceType.Budget && b.getBudgetVersionId() == versionId) bud = bud.add(net);
            else if (b.getBalanceType() == BalanceType.Encumbrance) enc = enc.add(net);
            else if (b.getBalanceType() == BalanceType.Actual) act = act.add(net);
        }
        return new Triple(bud, enc, act);
    }

    public FundsResult check(long ledgerId, LocalDate date, List<Map.Entry<Long, BigDecimal>> lines) {
        Map<Long, BigDecimal> grouped = new LinkedHashMap<>();
        for (Map.Entry<Long, BigDecimal> l : lines) {
            grouped.merge(l.getKey(), l.getValue(), BigDecimal::add);
        }
        AccountingPeriod period = periodFor(ledgerId, date);
        Map<Long, BudgetControl> resolved = resolve(ledgerId, grouped.keySet());
        Map<Long, String> codes = new HashMap<>();
        if (!grouped.isEmpty()) combos.findByIdIn(grouped.keySet()).forEach(c -> codes.put(c.getId(), c.getCode()));

        List<FundsLine> out = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> e : grouped.entrySet()) {
            long ccid = e.getKey();
            BigDecimal req = e.getValue();
            BudgetControl c = resolved.get(ccid);
            String code = codes.getOrDefault(ccid, "");
            if (c == null) {
                out.add(new FundsLine(ccid, code, null, null, null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, req, BigDecimal.ZERO, true));
                continue;
            }
            Triple t = amounts(ledgerId, c.getBudgetVersionId(), ccid, period, c.getTimeBasis());
            BigDecimal avail = t.budget().subtract(t.encumbrance()).subtract(t.actual());
            out.add(new FundsLine(ccid, code, c.getId(), c.getControlType(), c.getTimeBasis(),
                    t.budget(), t.encumbrance(), t.actual(), req, avail, req.compareTo(avail) <= 0));
        }

        String overall = out.stream().anyMatch(l -> !l.passed() && l.controlType() == BudgetControlType.Absolute)
                ? "Fail"
                : out.stream().anyMatch(l -> !l.passed()) ? "Warning" : "Pass";
        return new FundsResult(overall, out);
    }
}
