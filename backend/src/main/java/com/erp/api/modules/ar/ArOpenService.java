package com.erp.api.modules.ar;

import com.erp.api.modules.gl.*;
import com.erp.api.modules.om.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ArOpenService {
    public static final List<String> AGING_BUCKETS = List.of("Current", "1-30", "31-60", "61-90", "91-180", "180+");

    private final ArTransactionRepository txns;
    private final ArReceiptRepository receipts;
    private final ArApplicationRepository apps;
    private final ArSetupRepository setups;
    private final ArRevaluationRunRepository revalRuns;
    private final CustomerRepository customers;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final CodeCombinationRepository combos;
    private final JournalLineRepository jLines;
    private final DeliveryRepository deliveries;
    private final SalesOrderRepository orders;
    private final GlBalanceService glBalances;
    private final ArPeriodService arPeriods;
    private final ArCashCore core;
    private final AccessService access;

    public ArOpenService(
            ArTransactionRepository txns, ArReceiptRepository receipts, ArApplicationRepository apps,
            ArSetupRepository setups, ArRevaluationRunRepository revalRuns, CustomerRepository customers,
            OperatingUnitRepository ous, LedgerRepository ledgers, CodeCombinationRepository combos,
            JournalLineRepository jLines, DeliveryRepository deliveries, SalesOrderRepository orders,
            GlBalanceService glBalances, ArPeriodService arPeriods, ArCashCore core, AccessService access
    ) {
        this.txns = txns;
        this.receipts = receipts;
        this.apps = apps;
        this.setups = setups;
        this.revalRuns = revalRuns;
        this.customers = customers;
        this.ous = ous;
        this.ledgers = ledgers;
        this.combos = combos;
        this.jLines = jLines;
        this.deliveries = deliveries;
        this.orders = orders;
        this.glBalances = glBalances;
        this.arPeriods = arPeriods;
        this.core = core;
        this.access = access;
    }

    public record HeldReceipt(ArReceipt receipt, BigDecimal held) {
        public BigDecimal heldFunctional() { return ArRules.round2(held.multiply(receipt.getRate())); }
    }

    public record AgingRow(Long customerId, String customerNumber, String customerName,
                           BigDecimal[] buckets, BigDecimal unapplied) {
        public BigDecimal total() {
            return buckets[0].add(buckets[1]).add(buckets[2]).add(buckets[3]).add(buckets[4]).add(buckets[5]);
        }
        public BigDecimal net() { return total().subtract(unapplied); }
    }

    public List<ArTransaction> openItems(Collection<Long> ouIds, Long customerId, LocalDate asOfGlDate) {
        if (ouIds.isEmpty()) return List.of();
        return txns.findByOperatingUnitIdInAndStatus(ouIds, ArTransactionStatus.Complete).stream()
                .filter(t -> t.getAmountDue().compareTo(BigDecimal.ZERO) != 0)
                .filter(t -> customerId == null || t.getCustomerId() == customerId)
                .filter(t -> asOfGlDate == null || !t.getGlDate().isAfter(asOfGlDate))
                .toList();
    }

    public List<HeldReceipt> heldReceipts(Collection<Long> ouIds, Long customerId, LocalDate asOf) {
        if (ouIds.isEmpty()) return List.of();
        List<ArReceipt> rcts = receipts.findByOperatingUnitIdInAndStatus(ouIds, ArReceiptStatus.Confirmed).stream()
                .filter(r -> customerId == null || Objects.equals(r.getCustomerId(), customerId))
                .filter(r -> asOf == null || !r.getReceiptDate().isAfter(asOf))
                .toList();
        if (rcts.isEmpty()) return List.of();
        List<Long> ids = rcts.stream().map(ArReceipt::getId).toList();
        Map<Long, BigDecimal> onAcct = new HashMap<>();
        for (ArApplication a : apps.findByReceiptIdInAndKindAndStatus(ids, ArApplicationKind.OnAccount, ArApplicationStatus.Applied)) {
            if (a.getReceiptId() != null) onAcct.merge(a.getReceiptId(), a.getAmount(), BigDecimal::add);
        }
        List<HeldReceipt> out = new ArrayList<>();
        for (ArReceipt r : rcts) {
            BigDecimal h = ArRules.unapplied(r).add(onAcct.getOrDefault(r.getId(), BigDecimal.ZERO));
            if (h.compareTo(BigDecimal.ZERO) > 0) out.add(new HeldReceipt(r, h));
        }
        return out;
    }

    public BigDecimal openBalanceAllOus(long customerId) {
        List<Long> allOus = ous.findAll().stream().map(OperatingUnit::getId).toList();
        BigDecimal itemsSum = openItems(allOus, customerId, null).stream()
                .map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal heldSum = heldReceipts(allOus, customerId, null).stream()
                .map(HeldReceipt::heldFunctional).reduce(BigDecimal.ZERO, BigDecimal::add);
        return itemsSum.subtract(heldSum);
    }

    public Map<String, Object> customerAccount(long customerId, Long ouId) {
        Customer cu = customers.findById(customerId).orElseThrow(() -> new DomainException("Customer not found."));
        List<Long> ouIds = core.visibleOus(ArPerm.VIEW, ouId);
        LocalDate td = ArRules.today();

        List<ArTransaction> items = openItems(ouIds, customerId, null).stream()
                .sorted(Comparator.comparing((ArTransaction t) -> t.getDueDate() != null ? t.getDueDate() : t.getTransactionDate())
                        .thenComparingLong(ArTransaction::getId))
                .toList();
        List<HeldReceipt> held = heldReceipts(ouIds, customerId, null).stream()
                .sorted(Comparator.comparing(h -> h.receipt().getReceiptDate()))
                .toList();

        BigDecimal itemsTotal = items.stream().map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal heldTotal = held.stream().map(HeldReceipt::heldFunctional).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal balance = itemsTotal.subtract(heldTotal);
        BigDecimal overdue = items.stream().filter(t -> ArRules.daysOverdue(t, td) > 0)
                .map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal disputed = items.stream().filter(ArTransaction::isInDispute)
                .map(ArTransaction::getDisputeAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<Map<String, Object>> openItemViews = items.stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("number", t.getNumber());
            m.put("class", t.getTxnClass().name());
            m.put("operatingUnitId", t.getOperatingUnitId());
            m.put("transactionDate", t.getTransactionDate());
            m.put("dueDate", t.getDueDate());
            m.put("currency", t.getCurrency());
            m.put("amount", t.getAmount());
            m.put("amountApplied", t.getAmountApplied());
            m.put("amountAdjusted", t.getAmountAdjusted());
            m.put("amountDue", t.getAmountDue());
            m.put("functionalDue", ArRules.functionalDue(t));
            m.put("daysOverdue", ArRules.daysOverdue(t, td));
            m.put("inDispute", t.isInDispute());
            m.put("disputeAmount", t.getDisputeAmount());
            return m;
        }).toList();

        List<Map<String, Object>> receiptViews = held.stream().map(h -> {
            ArReceipt r = h.receipt();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("number", r.getNumber());
            m.put("receiptDate", r.getReceiptDate());
            m.put("currency", r.getCurrency());
            m.put("amount", r.getAmount());
            m.put("unapplied", h.held());
            m.put("functionalUnapplied", h.heldFunctional());
            m.put("reference", r.getReference());
            return m;
        }).toList();

        Map<String, Object> cuMap = new LinkedHashMap<>();
        cuMap.put("id", cu.getId());
        cuMap.put("number", cu.getNumber());
        cuMap.put("name", cu.getName());
        cuMap.put("nameAr", cu.getNameAr());
        cuMap.put("currency", cu.getCurrency());
        cuMap.put("creditLimit", cu.getCreditLimit());
        cuMap.put("creditHold", cu.isCreditHold());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("customer", cuMap);
        out.put("balance", balance);
        out.put("openItemsTotal", itemsTotal);
        out.put("unappliedTotal", heldTotal);
        out.put("overdue", overdue);
        out.put("creditLimit", cu.getCreditLimit());
        out.put("availableCredit", cu.getCreditLimit() == null ? null : cu.getCreditLimit().subtract(balance));
        out.put("disputed", disputed);
        out.put("openItems", openItemViews);
        out.put("receipts", receiptViews);
        return out;
    }

    public static int agingBucket(int daysPastDue) {
        if (daysPastDue <= 0) return 0;
        if (daysPastDue <= 30) return 1;
        if (daysPastDue <= 60) return 2;
        if (daysPastDue <= 90) return 3;
        if (daysPastDue <= 180) return 4;
        return 5;
    }

    public List<AgingRow> agingRows(Collection<Long> ouIds, LocalDate asOf, Long customerId) {
        List<ArTransaction> items = openItems(ouIds, customerId, asOf);
        List<HeldReceipt> held = heldReceipts(ouIds, customerId, asOf);
        Map<Long, Customer> custMap = new HashMap<>();
        customers.findAll().forEach(c -> custMap.put(c.getId(), c));

        Map<Long, BigDecimal[]> bucketsByCust = new LinkedHashMap<>();
        Map<Long, BigDecimal> unappliedByCust = new LinkedHashMap<>();
        for (ArTransaction t : items) {
            BigDecimal[] b = bucketsByCust.computeIfAbsent(t.getCustomerId(), k -> zero6());
            LocalDate base = t.getDueDate() != null ? t.getDueDate() : t.getTransactionDate();
            int days = (int) ChronoUnit.DAYS.between(base, asOf);
            int idx = agingBucket(days);
            b[idx] = b[idx].add(ArRules.functionalDue(t));
        }
        BigDecimal unidentified = BigDecimal.ZERO;
        for (HeldReceipt h : held) {
            if (h.receipt().getCustomerId() != null) {
                long cid = h.receipt().getCustomerId();
                bucketsByCust.computeIfAbsent(cid, k -> zero6());
                unappliedByCust.merge(cid, h.heldFunctional(), BigDecimal::add);
            } else {
                unidentified = unidentified.add(h.heldFunctional());
            }
        }

        List<AgingRow> rows = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal[]> e : bucketsByCust.entrySet()) {
            Customer c = custMap.get(e.getKey());
            rows.add(new AgingRow(e.getKey(), c == null ? "" : c.getNumber(), c == null ? "" : c.getName(),
                    e.getValue(), unappliedByCust.getOrDefault(e.getKey(), BigDecimal.ZERO)));
        }
        rows.sort(Comparator.comparing(AgingRow::customerName));
        if (unidentified.compareTo(BigDecimal.ZERO) != 0 && customerId == null) {
            rows.add(new AgingRow(null, "", "Unidentified receipts", zero6(), unidentified));
        }
        return rows;
    }

    public Map<String, Object> aging(LocalDate asOfDate, Long ouId, Long customerId) {
        LocalDate asOf = asOfDate != null ? asOfDate : ArRules.today();
        List<Long> ouIds = core.visibleOus(ArPerm.VIEW, ouId);
        List<AgingRow> rows = agingRows(ouIds, asOf, customerId);

        BigDecimal[] totals = zero6();
        BigDecimal unappSum = BigDecimal.ZERO;
        List<Map<String, Object>> rowViews = new ArrayList<>();
        for (AgingRow r : rows) {
            for (int i = 0; i < 6; i++) totals[i] = totals[i].add(r.buckets()[i]);
            unappSum = unappSum.add(r.unapplied());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("customerId", r.customerId());
            m.put("customerNumber", r.customerNumber());
            m.put("customerName", r.customerName());
            m.put("buckets", r.buckets());
            m.put("total", r.total());
            m.put("unapplied", r.unapplied().negate());
            m.put("net", r.net());
            rowViews.add(m);
        }
        BigDecimal grandTotal = totals[0].add(totals[1]).add(totals[2]).add(totals[3]).add(totals[4]).add(totals[5]);
        return Map.of(
                "asOf", asOf,
                "buckets", AGING_BUCKETS,
                "rows", rowViews,
                "totals", Map.of("buckets", totals, "total", grandTotal, "unapplied", unappSum.negate(), "net", grandTotal.subtract(unappSum))
        );
    }

    public Map<String, Object> summary(Long ouId, LocalDate asOfDate) {
        LocalDate d = asOfDate != null ? asOfDate : ArRules.today();
        List<Long> ouIds = core.visibleOus(ArPerm.VIEW, ouId);
        List<ArTransaction> items = openItems(ouIds, null, d);
        BigDecimal open = items.stream().map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overdue = items.stream()
                .filter(t -> t.getTxnClass() != ArTransactionClass.CreditMemo
                        && (t.getDueDate() != null ? t.getDueDate() : t.getTransactionDate()).isBefore(d))
                .map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        LocalDate from = d.minusDays(90);
        BigDecimal sales = txns.findByOperatingUnitIdInAndStatus(ouIds, ArTransactionStatus.Complete).stream()
                .filter(t -> t.getTransactionDate().isAfter(from) && !t.getTransactionDate().isAfter(d))
                .map(t -> ArRules.round2(t.getAmount().multiply(t.getRate())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dso = sales.compareTo(BigDecimal.ZERO) > 0
                ? open.multiply(BigDecimal.valueOf(90)).divide(sales, 1, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal overduePct = open.compareTo(BigDecimal.ZERO) > 0
                ? overdue.multiply(BigDecimal.valueOf(100)).divide(open, 1, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        return Map.of("asOf", d, "openAr", ArRules.round2(open), "overdue", ArRules.round2(overdue), "overduePct", overduePct, "dso", dso);
    }

    public Map<String, Object> analytics(Long ouId, LocalDate asOfDate) {
        LocalDate asOf = asOfDate != null ? asOfDate : ArRules.today();
        List<Long> ouIds = core.visibleOus(ArPerm.VIEW, ouId);
        List<ArTransaction> items = openItems(ouIds, null, asOf);
        BigDecimal open = items.stream().map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overdue = items.stream()
                .filter(t -> t.getTxnClass() != ArTransactionClass.CreditMemo
                        && (t.getDueDate() != null ? t.getDueDate() : t.getTransactionDate()).isBefore(asOf))
                .map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        LocalDate from = asOf.minusDays(90);
        List<ArTransaction> complete = txns.findByOperatingUnitIdInAndStatus(ouIds, ArTransactionStatus.Complete);
        BigDecimal sales = complete.stream()
                .filter(t -> t.getTransactionDate().isAfter(from) && !t.getTransactionDate().isAfter(asOf))
                .map(t -> ArRules.round2(t.getAmount().multiply(t.getRate())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dso = sales.compareTo(BigDecimal.ZERO) > 0
                ? open.multiply(BigDecimal.valueOf(90)).divide(sales, 1, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        BigDecimal overduePct = open.compareTo(BigDecimal.ZERO) > 0
                ? overdue.multiply(BigDecimal.valueOf(100)).divide(open, 1, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        List<AgingRow> aging = agingRows(ouIds, asOf, null);
        BigDecimal[] buckets = zero6();
        for (AgingRow r : aging) for (int i = 0; i < 6; i++) buckets[i] = buckets[i].add(r.buckets()[i]);

        Map<Long, Customer> custMap = new HashMap<>();
        customers.findAll().forEach(c -> custMap.put(c.getId(), c));
        Map<Long, List<ArTransaction>> byCust = new HashMap<>();
        items.forEach(t -> byCust.computeIfAbsent(t.getCustomerId(), k -> new ArrayList<>()).add(t));
        List<Map<String, Object>> topCustomers = byCust.entrySet().stream()
                .map(e -> {
                    Customer c = custMap.get(e.getKey());
                    BigDecimal bal = e.getValue().stream().map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal ovd = e.getValue().stream()
                            .filter(t -> t.getTxnClass() != ArTransactionClass.CreditMemo
                                    && (t.getDueDate() != null ? t.getDueDate() : t.getTransactionDate()).isBefore(asOf))
                            .map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("customerId", e.getKey());
                    m.put("number", c == null ? "" : c.getNumber());
                    m.put("name", c == null ? "" : c.getName());
                    m.put("balance", bal);
                    m.put("overdue", ovd);
                    return m;
                })
                .sorted(Comparator.comparing((Map<String, Object> m) -> (BigDecimal) m.get("balance")).reversed())
                .limit(10)
                .toList();

        LocalDate firstMonth = LocalDate.of(asOf.getYear(), asOf.getMonth(), 1).minusMonths(5);
        List<ArReceipt> confReceipts = receipts.findByOperatingUnitIdInAndStatus(ouIds, ArReceiptStatus.Confirmed);
        List<Map<String, Object>> months = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            LocalDate ms = firstMonth.plusMonths(i);
            int y = ms.getYear(), m = ms.getMonthValue();
            BigDecimal invSum = complete.stream()
                    .filter(t -> !t.getTransactionDate().isBefore(firstMonth) && !t.getTransactionDate().isAfter(asOf)
                            && t.getTransactionDate().getYear() == y && t.getTransactionDate().getMonthValue() == m)
                    .map(t -> t.getAmount().multiply(t.getRate())).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal colSum = confReceipts.stream()
                    .filter(r -> !r.getReceiptDate().isBefore(firstMonth) && !r.getReceiptDate().isAfter(asOf)
                            && r.getReceiptDate().getYear() == y && r.getReceiptDate().getMonthValue() == m)
                    .map(r -> r.getAmount().multiply(r.getRate())).reduce(BigDecimal.ZERO, BigDecimal::add);
            months.add(Map.of("month", String.format("%d-%02d", y, m),
                    "invoiced", ArRules.round2(invSum), "collected", ArRules.round2(colSum)));
        }

        Map<Long, ArTransaction> allTxnMap = new HashMap<>();
        complete.forEach(t -> allTxnMap.put(t.getId(), t));
        List<Long> payDays = new ArrayList<>();
        for (ArApplication a : apps.findByStatusAndKindAndReceiptIdIsNotNull(ArApplicationStatus.Applied, ArApplicationKind.Invoice)) {
            if (a.getAppliedToTransactionId() == null || !a.getGlDate().isAfter(from) || a.getGlDate().isAfter(asOf)) continue;
            ArTransaction t = allTxnMap.get(a.getAppliedToTransactionId());
            if (t != null) payDays.add(ChronoUnit.DAYS.between(t.getTransactionDate(), a.getGlDate()));
        }
        Double avgDaysToPay = payDays.isEmpty() ? null
                : BigDecimal.valueOf(payDays.stream().mapToLong(Long::longValue).average().orElse(0))
                        .setScale(1, RoundingMode.HALF_UP).doubleValue();

        BigDecimal disputed = items.stream().filter(ArTransaction::isInDispute)
                .map(t -> ArRules.round2(t.getDisputeAmount().multiply(t.getRate())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal unappliedCash = heldReceipts(ouIds, null, asOf).stream()
                .map(HeldReceipt::heldFunctional).reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("asOf", asOf);
        out.put("openAr", ArRules.round2(open));
        out.put("overdue", ArRules.round2(overdue));
        out.put("overduePct", overduePct);
        out.put("creditSales90", ArRules.round2(sales));
        out.put("dso", dso);
        out.put("avgDaysToPay", avgDaysToPay);
        out.put("disputed", disputed);
        out.put("unappliedCash", unappliedCash);
        out.put("aging", Map.of("labels", AGING_BUCKETS, "totals", buckets));
        out.put("topCustomers", topCustomers);
        out.put("months", months);
        return out;
    }

    public Map<String, Object> reconcile(long ledgerId, long periodId) {
        ArPeriodService.LedgerAndPeriod lp = arPeriods.resolve(ledgerId, periodId);
        access.ensure(ArPerm.VIEW, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        LocalDate end = lp.period().getEndDate();

        List<OperatingUnit> ledgerOus = ous.findAll().stream()
                .filter(o -> Objects.equals(o.getLedgerId(), ledgerId)).toList();
        List<Long> ouIds = ledgerOus.stream().map(OperatingUnit::getId).toList();
        Map<Long, ArSetup> setupMap = new HashMap<>();
        if (!ouIds.isEmpty()) setups.findByOperatingUnitIdIn(ouIds).forEach(s -> setupMap.put(s.getOperatingUnitId(), s));

        Set<Long> accts = new HashSet<>();
        setupMap.values().forEach(s -> { accts.add(s.getReceivableAccountId()); accts.add(s.getUnappliedAccountId()); });
        Map<Long, String> codes = new HashMap<>();
        if (!accts.isEmpty()) combos.findByIdIn(accts).forEach(c -> codes.put(c.getId(), c.getCode()));

        Map<Long, BigDecimal> glEnding = new HashMap<>();
        for (GlBalanceService.GlBalanceRow r : glBalances.get(ledgerId, periodId, BalanceType.Actual, 0L, null)) {
            if (accts.contains(r.ccid())) glEnding.put(r.ccid(), r.ending());
        }

        List<ArTransaction> items = openItems(ouIds, null, end);
        List<HeldReceipt> held = heldReceipts(ouIds, null, end);
        ArRevaluationRun reval = revalRuns.findByLedgerIdAndPeriodId(ledgerId, periodId).orElse(null);
        List<JournalLine> revalLines = reval != null && reval.getJournalId() != null
                ? jLines.findByJournalIdOrderByLineNumAsc(reval.getJournalId()).stream()
                        .filter(l -> accts.contains(l.getCodeCombinationId())).toList()
                : List.of();

        List<Long> distinctRecAccts = setupMap.values().stream().map(ArSetup::getReceivableAccountId).distinct().toList();
        List<Map<String, Object>> receivables = new ArrayList<>();
        for (Long acc : distinctRecAccts) {
            Set<Long> mineOus = new HashSet<>();
            setupMap.forEach((k, v) -> { if (v.getReceivableAccountId() == acc) mineOus.add(k); });
            BigDecimal sub = items.stream().filter(t -> mineOus.contains(t.getOperatingUnitId()))
                    .map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal rv = revalLines.stream().filter(l -> l.getCodeCombinationId() == acc)
                    .map(l -> l.getAccountedDr().subtract(l.getAccountedCr())).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal glBal = glEnding.getOrDefault(acc, BigDecimal.ZERO);
            List<Map<String, Object>> byOu = ledgerOus.stream().filter(o -> mineOus.contains(o.getId())).map(o -> {
                BigDecimal ouSub = items.stream().filter(t -> t.getOperatingUnitId() == o.getId())
                        .map(ArRules::functionalDue).reduce(BigDecimal.ZERO, BigDecimal::add);
                return Map.<String, Object>of("ouId", o.getId(), "ouCode", o.getCode(), "subledger", ouSub);
            }).toList();
            Map<String, Object> rm = new LinkedHashMap<>();
            rm.put("accountId", acc);
            rm.put("code", codes.get(acc));
            rm.put("subledger", sub);
            rm.put("revaluation", rv);
            rm.put("glBalance", glBal);
            rm.put("difference", glBal.subtract(sub).subtract(rv));
            rm.put("byOu", byOu);
            receivables.add(rm);
        }
        receivables.sort(Comparator.comparing(m -> String.valueOf(m.get("code"))));

        List<Long> distinctUnappAccts = setupMap.values().stream().map(ArSetup::getUnappliedAccountId).distinct().toList();
        List<Map<String, Object>> unapplied = new ArrayList<>();
        for (Long acc : distinctUnappAccts) {
            Set<Long> mineOus = new HashSet<>();
            setupMap.forEach((k, v) -> { if (v.getUnappliedAccountId() == acc) mineOus.add(k); });
            BigDecimal sub = held.stream().filter(h -> mineOus.contains(h.receipt().getOperatingUnitId()))
                    .map(HeldReceipt::heldFunctional).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal glBal = glEnding.getOrDefault(acc, BigDecimal.ZERO).negate();
            unapplied.add(Map.of("accountId", acc, "code", codes.getOrDefault(acc, ""), "receipts", sub,
                    "glBalance", glBal, "difference", glBal.subtract(sub)));
        }
        unapplied.sort(Comparator.comparing(m -> String.valueOf(m.get("code"))));

        List<ArTransaction> drafts = txns.findByLedgerIdAndStatusAndGlDateBetween(ledgerId, ArTransactionStatus.Draft, lp.period().getStartDate(), end);
        List<ArTransaction> unposted = txns.findByLedgerIdAndStatusAndGlDateLessThanEqual(ledgerId, ArTransactionStatus.Complete, end)
                .stream().filter(t -> t.getGlJournalId() == null && t.getAmount().compareTo(BigDecimal.ZERO) != 0).toList();

        BigDecimal totSub = receivables.stream().map(r -> (BigDecimal) r.get("subledger")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totRev = receivables.stream().map(r -> (BigDecimal) r.get("revaluation")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totGl = receivables.stream().map(r -> (BigDecimal) r.get("glBalance")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totDiff = receivables.stream().map(r -> (BigDecimal) r.get("difference")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal uRct = unapplied.stream().map(u -> (BigDecimal) u.get("receipts")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal uGl = unapplied.stream().map(u -> (BigDecimal) u.get("glBalance")).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal uDiff = unapplied.stream().map(u -> (BigDecimal) u.get("difference")).reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("subledger", totSub);
        totals.put("revaluation", totRev);
        totals.put("glBalance", totGl);
        totals.put("difference", totDiff);
        totals.put("unappliedReceipts", uRct);
        totals.put("unappliedGl", uGl);
        totals.put("unappliedDifference", uDiff);

        BigDecimal draftAmt = drafts.stream().map(t -> ArRules.round2(t.getAmount().multiply(t.getRate()))).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal unpostedAmt = unposted.stream().map(t -> ArRules.round2(t.getAmount().multiply(t.getRate()))).reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ledgerId", ledgerId);
        out.put("periodId", periodId);
        out.put("periodName", lp.period().getName());
        out.put("periodEnd", end);
        out.put("currency", lp.ledger().getCurrency());
        out.put("receivables", receivables);
        out.put("unapplied", unapplied);
        out.put("totals", totals);
        out.put("drafts", Map.of("count", drafts.size(), "amount", draftAmt));
        out.put("unposted", Map.of("count", unposted.size(), "amount", unpostedAmt));
        return out;
    }

    public Map<String, Object> closeChecks(long ledgerId, long periodId) {
        ArPeriodService.LedgerAndPeriod lp = arPeriods.resolve(ledgerId, periodId);
        access.ensure(ArPerm.VIEW, ScopeType.LegalEntity, lp.ledger().getLegalEntityId());
        LocalDate end = lp.period().getEndDate();
        List<Long> ouIds = ous.findAll().stream()
                .filter(o -> Objects.equals(o.getLedgerId(), ledgerId)).map(OperatingUnit::getId).toList();
        Set<Long> ouSet = new HashSet<>(ouIds);

        List<Map<String, Object>> checks = new ArrayList<>();
        List<ArPeriodService.ArBlockingDoc> drafts = arPeriods.blocking(ledgerId, lp.period().getStartDate(), end);
        checks.add(checkRow("DRAFTS", "Blocker", "Draft transactions dated in the period must be completed or cancelled.", drafts.size(), BigDecimal.ZERO));

        List<HeldReceipt> held = heldReceipts(ouIds, null, end);
        BigDecimal heldAmt = held.stream().map(HeldReceipt::heldFunctional).reduce(BigDecimal.ZERO, BigDecimal::add);
        checks.add(checkRow("UNAPPLIED_RECEIPTS", "Warning", "Receipts still hold unapplied cash.", held.size(), heldAmt));

        long foreignCount = txns.findByLedgerIdAndStatusAndGlDateLessThanEqual(ledgerId, ArTransactionStatus.Complete, end).stream()
                .filter(t -> !t.getCurrency().equalsIgnoreCase(lp.ledger().getCurrency()) && t.getAmountDue().compareTo(BigDecimal.ZERO) != 0)
                .count();
        boolean revalued = revalRuns.findByLedgerIdAndPeriodId(ledgerId, periodId)
                .map(r -> r.getJournalId() != null).orElse(false);
        checks.add(checkRow("REVALUATION", "Warning", "Open foreign-currency receivables exist and the period has not been revalued.",
                foreignCount > 0 && !revalued ? (int) foreignCount : 0, BigDecimal.ZERO));

        Map<Long, Long> soOu = new HashMap<>();
        orders.findAll().forEach(o -> soOu.put(o.getId(), o.getOperatingUnitId()));
        int uninvoiced = (int) deliveries.findByStatusAndIsReturnFalseAndArTransactionIdIsNullOrderByIdAsc(DeliveryStatus.Shipped).stream()
                .filter(d -> d.getShipDate() != null && !d.getShipDate().isBefore(lp.period().getStartDate()) && !d.getShipDate().isAfter(end)
                        && ouSet.contains(soOu.get(d.getSalesOrderId())))
                .count();
        checks.add(checkRow("UNINVOICED_SHIPMENTS", "Warning", "Shipped deliveries in the period have no invoice yet.", uninvoiced, BigDecimal.ZERO));

        Map<String, Object> rec = reconcile(ledgerId, periodId);
        @SuppressWarnings("unchecked")
        BigDecimal diff = ((Map<String, BigDecimal>) rec.get("totals")).get("difference");
        checks.add(checkRow("RECONCILIATION", "Warning", "The sub-ledger does not agree with the GL receivable accounts.",
                diff.compareTo(BigDecimal.ZERO) != 0 ? 1 : 0, diff));

        boolean canClose = checks.stream().noneMatch(c -> "Blocker".equals(c.get("severity")) && ((Integer) c.get("count")) > 0);
        return Map.of("ledgerId", ledgerId, "periodId", periodId, "periodName", lp.period().getName(), "canClose", canClose, "checks", checks);
    }

    private static Map<String, Object> checkRow(String code, String severity, String message, int count, BigDecimal amount) {
        return Map.of("code", code, "severity", severity, "message", message, "count", count, "amount", amount);
    }

    private static BigDecimal[] zero6() {
        return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    }
}
