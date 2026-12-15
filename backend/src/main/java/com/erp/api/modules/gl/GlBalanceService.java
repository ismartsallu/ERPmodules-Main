package com.erp.api.modules.gl;

import com.erp.api.modules.org.*;
import com.erp.api.shared.DomainException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
public class GlBalanceService {
    private final GlBalanceRepository balances;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periodsRepo;
    private final CodeCombinationRepository combos;
    private final CoaSegmentRepository segmentsRepo;
    private final SegmentValueRepository valuesRepo;
    private final CoaService coaService;

    public GlBalanceService(
            GlBalanceRepository balances,
            LedgerRepository ledgers,
            AccountingPeriodRepository periodsRepo,
            CodeCombinationRepository combos,
            CoaSegmentRepository segmentsRepo,
            SegmentValueRepository valuesRepo,
            CoaService coaService
    ) {
        this.balances = balances;
        this.ledgers = ledgers;
        this.periodsRepo = periodsRepo;
        this.combos = combos;
        this.segmentsRepo = segmentsRepo;
        this.valuesRepo = valuesRepo;
        this.coaService = coaService;
    }

    public record SegRange(int num, String from, String to) {}
    public record GlFilter(List<SegRange> ranges, List<Long> parents) {}
    public record GlBalanceRow(long ccid, String code, String description, String accountType, List<String> segments,
                               BigDecimal opening, BigDecimal periodDr, BigDecimal periodCr, BigDecimal ending) {}
    public record RollupNode(long valueId, String value, String description, Long parentId, boolean isSummary, int level,
                             BigDecimal opening, BigDecimal periodDr, BigDecimal periodCr, BigDecimal ending) {}
    public record Amounts(BigDecimal opening, BigDecimal dr, BigDecimal cr, BigDecimal ending) {}
    public record InquiryRow(long periodId, String period, int fiscalYear, int periodNum, Amounts actual, Amounts budget, Amounts encumbrance) {}
    public record Imbalance(String company, BigDecimal dr, BigDecimal cr, BigDecimal difference) {}
    public record Validation(boolean ok, BigDecimal totalDr, BigDecimal totalCr, String balancingSegment, List<Imbalance> imbalances) {}

    @Transactional
    public void add(long ledgerId, long ccid, long periodId, BalanceType type, long budgetVersionId, BigDecimal dr, BigDecimal cr) {
        GlBalance b = balances.findLocked(ledgerId, ccid, periodId, type, budgetVersionId).orElse(null);
        if (b == null) {
            GlBalance nb = new GlBalance();
            nb.setLedgerId(ledgerId);
            nb.setCodeCombinationId(ccid);
            nb.setPeriodId(periodId);
            nb.setBalanceType(type);
            nb.setBudgetVersionId(budgetVersionId);
            nb.setPeriodDr(dr);
            nb.setPeriodCr(cr);
            try {
                balances.saveAndFlush(nb);
                return;
            } catch (DataIntegrityViolationException ex) {
                b = balances.findLocked(ledgerId, ccid, periodId, type, budgetVersionId).orElseThrow(() -> ex);
            }
        }
        b.setPeriodDr(b.getPeriodDr().add(dr));
        b.setPeriodCr(b.getPeriodCr().add(cr));
        balances.save(b);
    }

    private Ledger ledgerPeriod(long ledgerId, long periodId) {
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        boolean exists = periodsRepo.findByCalendar(ledger.getCalendarId(), null).stream().anyMatch(p -> p.getId() == periodId);
        if (!exists) throw new DomainException("Period not found for this ledger.");
        return ledger;
    }

    public List<GlBalanceRow> get(long ledgerId, long periodId, BalanceType type, long budgetVersionId, GlFilter filter) {
        Ledger ledger = ledgerPeriod(ledgerId, periodId);
        List<AccountingPeriod> calPeriods = periodsRepo.findByCalendar(ledger.getCalendarId(), null);
        Map<Long, AccountingPeriod> pById = new HashMap<>();
        calPeriods.forEach(p -> pById.put(p.getId(), p));
        AccountingPeriod target = pById.get(periodId);

        List<GlBalance> bRows = balances.findByLedgerIdAndBalanceTypeAndBudgetVersionId(ledgerId, type, budgetVersionId);
        Map<Long, BigDecimal[]> agg = new HashMap<>(); // [opening, dr, cr]
        Set<Long> ccIds = new HashSet<>();
        for (GlBalance b : bRows) {
            AccountingPeriod bp = pById.get(b.getPeriodId());
            if (bp == null) continue;
            if (bp.getFiscalYear() > target.getFiscalYear()
                    || (bp.getFiscalYear() == target.getFiscalYear() && bp.getPeriodNum() > target.getPeriodNum())) {
                continue;
            }
            ccIds.add(b.getCodeCombinationId());
        }
        Map<Long, CodeCombination> ccMap = new HashMap<>();
        if (!ccIds.isEmpty()) combos.findByIdIn(ccIds).forEach(c -> ccMap.put(c.getId(), c));

        for (GlBalance b : bRows) {
            AccountingPeriod bp = pById.get(b.getPeriodId());
            if (bp == null) continue;
            if (bp.getFiscalYear() > target.getFiscalYear()
                    || (bp.getFiscalYear() == target.getFiscalYear() && bp.getPeriodNum() > target.getPeriodNum())) {
                continue;
            }
            CodeCombination cc = ccMap.get(b.getCodeCombinationId());
            if (cc == null) continue;
            BigDecimal[] arr = agg.computeIfAbsent(cc.getId(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            if (bp.getId() == target.getId()) {
                arr[1] = arr[1].add(b.getPeriodDr());
                arr[2] = arr[2].add(b.getPeriodCr());
            } else {
                boolean carries = cc.getAccountType() == AccountType.Asset
                        || cc.getAccountType() == AccountType.Liability
                        || cc.getAccountType() == AccountType.Equity;
                if (bp.getFiscalYear() == target.getFiscalYear() || carries) {
                    arr[0] = arr[0].add(b.getPeriodDr().subtract(b.getPeriodCr()));
                }
            }
        }

        record ParentSet(int num, Set<String> values) {}
        List<ParentSet> parentSets = new ArrayList<>();
        if (filter != null && filter.parents() != null) {
            List<CoaSegment> coaSegs = segmentsRepo.findByCoaIdOrderBySegmentNumAsc(ledger.getCoaId());
            Map<Long, Integer> segNumById = new HashMap<>();
            coaSegs.forEach(s -> segNumById.put(s.getId(), s.getSegmentNum()));
            for (long pid : filter.parents()) {
                List<Long> descIds = coaService.descendantValueIds(pid);
                if (descIds.isEmpty()) throw new DomainException("Parent value not found.");
                List<SegmentValue> dVals = valuesRepo.findAllById(descIds);
                int segNum = segNumById.getOrDefault(dVals.get(0).getSegmentId(), 0);
                Set<String> set = new HashSet<>();
                dVals.forEach(x -> set.add(x.getValue()));
                parentSets.add(new ParentSet(segNum, set));
            }
        }

        CoaSegment nat = ledger.getCoaId() == null ? null : segmentsRepo.findByCoaIdOrderBySegmentNumAsc(ledger.getCoaId()).stream()
                .filter(s -> s.getQualifier() == SegmentQualifier.NaturalAccount).findFirst().orElse(null);
        Map<String, String> descMap = new HashMap<>();
        if (nat != null) {
            valuesRepo.findBySegmentIdOrderByValueAsc(nat.getId()).forEach(v -> descMap.put(v.getValue(), v.getDescription()));
        }

        List<GlBalanceRow> out = new ArrayList<>();
        List<CodeCombination> sortedCcs = ccMap.values().stream()
                .sorted(Comparator.comparing(CodeCombination::getCode))
                .toList();
        for (CodeCombination cc : sortedCcs) {
            List<String> segs = cc.getSegments();
            if (filter != null && filter.ranges() != null) {
                boolean ok = filter.ranges().stream().allMatch(f -> f.num() >= 1 && f.num() <= segs.size()
                        && (f.from() == null || segs.get(f.num() - 1).compareTo(f.from()) >= 0)
                        && (f.to() == null || segs.get(f.num() - 1).compareTo(f.to()) <= 0));
                if (!ok) continue;
            }
            boolean parentOk = parentSets.stream().allMatch(ps -> ps.num() >= 1 && ps.num() <= segs.size() && ps.values().contains(segs.get(ps.num() - 1)));
            if (!parentOk) continue;

            BigDecimal[] a = agg.get(cc.getId());
            String desc = (nat != null && nat.getSegmentNum() <= segs.size() && descMap.containsKey(segs.get(nat.getSegmentNum() - 1)))
                    ? descMap.get(segs.get(nat.getSegmentNum() - 1)) : cc.getCode();
            out.add(new GlBalanceRow(cc.getId(), cc.getCode(), desc, cc.getAccountType().name(), segs,
                    a[0], a[1], a[2], a[0].add(a[1]).subtract(a[2])));
        }
        return out;
    }

    public List<RollupNode> rollup(long ledgerId, long periodId, int segmentNum, Long parentValueId) {
        Ledger ledger = ledgerPeriod(ledgerId, periodId);
        CoaSegment seg = ledger.getCoaId() == null ? null : segmentsRepo.findByCoaIdOrderBySegmentNumAsc(ledger.getCoaId()).stream()
                .filter(s -> s.getSegmentNum() == segmentNum).findFirst().orElse(null);
        if (seg == null) throw new DomainException("Segment not found in the ledger's chart of accounts.");

        List<SegmentValue> values = valuesRepo.findBySegmentIdOrderByValueAsc(seg.getId());
        Map<Long, SegmentValue> byId = new HashMap<>();
        Map<String, SegmentValue> byValue = new HashMap<>();
        Map<Long, BigDecimal[]> tot = new HashMap<>();
        for (SegmentValue v : values) {
            byId.put(v.getId(), v);
            byValue.put(v.getValue(), v);
            tot.put(v.getId(), new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
        }

        for (GlBalanceRow r : get(ledgerId, periodId, BalanceType.Actual, 0, null)) {
            if (segmentNum > r.segments().size()) continue;
            SegmentValue v = byValue.get(r.segments().get(segmentNum - 1));
            if (v == null) continue;
            Long id = v.getId();
            while (id != null && byId.containsKey(id)) {
                BigDecimal[] arr = tot.get(id);
                arr[0] = arr[0].add(r.opening());
                arr[1] = arr[1].add(r.periodDr());
                arr[2] = arr[2].add(r.periodCr());
                id = byId.get(id).getParentId();
            }
        }

        Map<Long, List<SegmentValue>> children = new HashMap<>();
        for (SegmentValue v : values) {
            children.computeIfAbsent(v.getParentId(), k -> new ArrayList<>()).add(v);
        }

        List<RollupNode> res = new ArrayList<>();
        if (parentValueId != null) {
            SegmentValue pv = byId.get(parentValueId);
            if (pv == null) throw new DomainException("Parent value not found in this segment.");
            walkRollup(pv, 0, tot, children, res);
        } else {
            List<SegmentValue> roots = values.stream()
                    .filter(v -> v.getParentId() == null || !byId.containsKey(v.getParentId()))
                    .sorted(Comparator.comparing(SegmentValue::getValue))
                    .toList();
            for (SegmentValue root : roots) walkRollup(root, 0, tot, children, res);
        }
        return res;
    }

    private void walkRollup(SegmentValue v, int level, Map<Long, BigDecimal[]> tot, Map<Long, List<SegmentValue>> children, List<RollupNode> res) {
        BigDecimal[] x = tot.get(v.getId());
        if (x[0].signum() == 0 && x[1].signum() == 0 && x[2].signum() == 0) return;
        res.add(new RollupNode(v.getId(), v.getValue(), v.getDescription(), v.getParentId(), v.isSummary(), level,
                x[0], x[1], x[2], x[0].add(x[1]).subtract(x[2])));
        List<SegmentValue> kids = new ArrayList<>(children.getOrDefault(v.getId(), List.of()));
        kids.sort(Comparator.comparing(SegmentValue::getValue));
        for (SegmentValue c : kids) walkRollup(c, level + 1, tot, children, res);
    }

    public List<InquiryRow> inquiry(long ledgerId, long ccid, long fromPeriodId, long toPeriodId, Long budgetVersionId) {
        Ledger ledger = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        CodeCombination cc = combos.findById(ccid)
                .filter(c -> Objects.equals(c.getCoaId(), ledger.getCoaId()))
                .orElseThrow(() -> new DomainException("Account not found in the ledger's chart of accounts."));
        List<AccountingPeriod> periods = periodsRepo.findByCalendar(ledger.getCalendarId(), null);

        int from = -1, to = -1;
        for (int i = 0; i < periods.size(); i++) {
            if (periods.get(i).getId() == fromPeriodId) from = i;
            if (periods.get(i).getId() == toPeriodId) to = i;
        }
        if (from < 0 || to < 0) throw new DomainException("Period not found for this ledger.");
        if (from > to) throw new DomainException("From period must not be after To period.");

        List<GlBalance> all = balances.findByLedgerIdAndCodeCombinationId(ledgerId, ccid);
        Long bv = budgetVersionId != null ? budgetVersionId : all.stream()
                .filter(b -> b.getBalanceType() == BalanceType.Budget)
                .map(GlBalance::getBudgetVersionId)
                .max(Long::compareTo).orElse(null);

        boolean carries = cc.getAccountType() == AccountType.Asset
                || cc.getAccountType() == AccountType.Liability
                || cc.getAccountType() == AccountType.Equity;
        Map<Long, AccountingPeriod> byId = new HashMap<>();
        periods.forEach(p -> byId.put(p.getId(), p));

        List<GlBalance> actRows = all.stream().filter(b -> b.getBalanceType() == BalanceType.Actual).toList();
        List<GlBalance> budRows = bv == null ? List.of() : all.stream().filter(b -> b.getBalanceType() == BalanceType.Budget && b.getBudgetVersionId() == bv).toList();
        List<GlBalance> encRows = all.stream().filter(b -> b.getBalanceType() == BalanceType.Encumbrance).toList();
        Amounts zero = new Amounts(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        List<InquiryRow> out = new ArrayList<>();
        for (int i = from; i <= to; i++) {
            AccountingPeriod p = periods.get(i);
            Amounts act = actRows.isEmpty() ? zero : calcSeries(actRows, byId, p, carries);
            Amounts bud = budRows.isEmpty() ? null : calcSeries(budRows, byId, p, carries);
            Amounts enc = encRows.isEmpty() ? null : calcSeries(encRows, byId, p, carries);
            out.add(new InquiryRow(p.getId(), p.getName(), p.getFiscalYear(), p.getPeriodNum(), act, bud, enc));
        }
        return out;
    }

    private Amounts calcSeries(List<GlBalance> rows, Map<Long, AccountingPeriod> byId, AccountingPeriod p, boolean carries) {
        BigDecimal opening = BigDecimal.ZERO, dr = BigDecimal.ZERO, cr = BigDecimal.ZERO;
        for (GlBalance b : rows) {
            AccountingPeriod q = byId.get(b.getPeriodId());
            if (q == null) continue;
            if (b.getPeriodId() == p.getId()) {
                dr = dr.add(b.getPeriodDr());
                cr = cr.add(b.getPeriodCr());
            } else if ((q.getFiscalYear() < p.getFiscalYear() || (q.getFiscalYear() == p.getFiscalYear() && q.getPeriodNum() < p.getPeriodNum()))
                    && (q.getFiscalYear() == p.getFiscalYear() || carries)) {
                opening = opening.add(b.getPeriodDr().subtract(b.getPeriodCr()));
            }
        }
        return new Amounts(opening, dr, cr, opening.add(dr).subtract(cr));
    }

    public Validation validate(long ledgerId, long periodId) {
        Ledger ledger = ledgerPeriod(ledgerId, periodId);
        CoaSegment seg = ledger.getCoaId() == null ? null : segmentsRepo.findByCoaIdOrderBySegmentNumAsc(ledger.getCoaId()).stream()
                .filter(s -> s.getQualifier() == SegmentQualifier.Balancing).findFirst().orElse(null);
        int n = seg != null ? seg.getSegmentNum() : 0;
        List<GlBalance> bRows = balances.findByLedgerIdAndPeriodIdAndBalanceType(ledgerId, periodId, BalanceType.Actual);
        Set<Long> ccIds = new HashSet<>();
        bRows.forEach(b -> ccIds.add(b.getCodeCombinationId()));
        Map<Long, CodeCombination> ccMap = new HashMap<>();
        if (!ccIds.isEmpty()) combos.findByIdIn(ccIds).forEach(c -> ccMap.put(c.getId(), c));

        Map<String, BigDecimal[]> grouped = new TreeMap<>(Comparator.nullsFirst(Comparator.naturalOrder()));
        for (GlBalance b : bRows) {
            CodeCombination cc = ccMap.get(b.getCodeCombinationId());
            String company = (n > 0 && cc != null && cc.getSegments().size() >= n) ? cc.getSegments().get(n - 1) : null;
            BigDecimal[] sums = grouped.computeIfAbsent(company, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            sums[0] = sums[0].add(b.getPeriodDr());
            sums[1] = sums[1].add(b.getPeriodCr());
        }

        BigDecimal totalDr = BigDecimal.ZERO, totalCr = BigDecimal.ZERO;
        List<Imbalance> bad = new ArrayList<>();
        for (Map.Entry<String, BigDecimal[]> e : grouped.entrySet()) {
            BigDecimal dr = e.getValue()[0];
            BigDecimal cr = e.getValue()[1];
            totalDr = totalDr.add(dr);
            totalCr = totalCr.add(cr);
            if (dr.compareTo(cr) != 0) {
                bad.add(new Imbalance(e.getKey(), dr, cr, dr.subtract(cr)));
            }
        }
        return new Validation(bad.isEmpty(), totalDr, totalCr, seg != null ? seg.getCode() : null, bad);
    }
}
