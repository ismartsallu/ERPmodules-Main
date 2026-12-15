package com.erp.api.modules.ar;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class PaymentPlanService {
    public static final String DOC_TYPE = "AR_PAYMENT_PLAN";

    public record InstallmentInput(LocalDate dueDate, BigDecimal amount) {}
    public record PaymentPlanInput(long customerId, List<Long> transactionIds,
                                   List<InstallmentInput> installments, String notes) {}

    private final ArPaymentPlanRepository plans;
    private final ArPaymentPlanInstallmentRepository installments;
    private final CustomerRepository customers;
    private final ArTransactionRepository txns;
    private final ArReceiptRepository receipts;
    private final ArCashCore core;
    private final AccessService access;

    public PaymentPlanService(
            ArPaymentPlanRepository plans,
            ArPaymentPlanInstallmentRepository installments,
            CustomerRepository customers,
            ArTransactionRepository txns,
            ArReceiptRepository receipts,
            ArCashCore core,
            AccessService access
    ) {
        this.plans = plans;
        this.installments = installments;
        this.customers = customers;
        this.txns = txns;
        this.receipts = receipts;
        this.core = core;
        this.access = access;
    }

    public static Set<Long> parseIds(String s) {
        Set<Long> out = new LinkedHashSet<>();
        if (s == null || s.isBlank()) return out;
        for (String p : s.split(",")) {
            try {
                long v = Long.parseLong(p.trim());
                if (v != 0) out.add(v);
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    @Transactional
    public ArPaymentPlan create(PaymentPlanInput i) {
        Customer cu = customers.findById(i.customerId()).orElseThrow(() -> new DomainException("Customer not found."));
        if (i.transactionIds() == null || i.transactionIds().isEmpty()) throw new DomainException("Select at least one transaction.");
        if (i.installments() == null || i.installments().isEmpty()) throw new DomainException("Add at least one installment.");

        List<Long> ids = i.transactionIds().stream().distinct().toList();
        List<ArTransaction> tList = txns.findByIdIn(ids);
        if (tList.size() != ids.size()) throw new DomainException("A transaction was not found.");

        for (ArTransaction t : tList) {
            access.ensure(ArPerm.COLLECTIONS, ScopeType.OperatingUnit, t.getOperatingUnitId());
            if (t.getCustomerId() != cu.getId()) throw new DomainException(t.getNumber() + " belongs to another customer.");
            if (t.getStatus() != ArTransactionStatus.Complete || t.getAmountDue().compareTo(BigDecimal.ZERO) <= 0) {
                throw new DomainException(t.getNumber() + " has no open balance.");
            }
        }
        if (tList.stream().map(ArTransaction::getCurrency).distinct().count() > 1) {
            throw new DomainException("A plan can only cover transactions in one currency.");
        }

        Set<Long> taken = new HashSet<>();
        for (ArPaymentPlan p : plans.findByCustomerIdAndStatus(cu.getId(), PaymentPlanStatus.Active)) {
            taken.addAll(parseIds(p.getTransactionIds()));
        }
        for (ArTransaction t : tList) {
            if (taken.contains(t.getId())) {
                throw new DomainException(t.getNumber() + " is already covered by an active payment plan.");
            }
        }

        List<InstallmentInput> inst = i.installments().stream()
                .sorted(Comparator.comparing(InstallmentInput::dueDate))
                .toList();
        if (inst.stream().map(InstallmentInput::dueDate).distinct().count() != inst.size()) {
            throw new DomainException("Installment due dates must differ.");
        }
        BigDecimal total = BigDecimal.ZERO;
        for (InstallmentInput x : inst) {
            if (x.amount() == null || x.amount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new DomainException("Installment amounts must be positive.");
            }
            total = total.add(x.amount());
        }
        BigDecimal open = tList.stream().map(ArTransaction::getAmountDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(open) > 0) {
            throw new DomainException(String.format(Locale.ROOT,
                    "The installments (%.2f) exceed the open balance of the covered transactions (%.2f).", total, open));
        }

        long ou = tList.get(0).getOperatingUnitId();
        ArPaymentPlan plan = new ArPaymentPlan();
        plan.setCustomerId(cu.getId());
        plan.setCurrency(tList.get(0).getCurrency());
        plan.setTotalAmount(ArRules.round2(total));
        plan.setStatus(PaymentPlanStatus.Active);
        plan.setNotes(i.notes() == null || i.notes().isBlank() ? null : i.notes().trim());
        plan.setTransactionIds(String.join(",", ids.stream().map(String::valueOf).toList()));
        plan.setNumber(core.nextNumber(DOC_TYPE, "PP", ou, ArRules.today()));
        plan = plans.saveAndFlush(plan);

        for (int n = 0; n < inst.size(); n++) {
            InstallmentInput x = inst.get(n);
            ArPaymentPlanInstallment row = new ArPaymentPlanInstallment();
            row.setPlanId(plan.getId());
            row.setSequence(n + 1);
            row.setDueDate(x.dueDate());
            row.setAmount(ArRules.round2(x.amount()));
            row.setStatus(InstallmentStatus.Due);
            installments.save(row);
        }
        return plan;
    }

    @Transactional
    public void cancel(long id) {
        ArPaymentPlan p = plans.findById(id).orElseThrow(() -> new DomainException("Payment plan not found."));
        if (p.getStatus() != PaymentPlanStatus.Active) throw new DomainException("A " + p.getStatus() + " plan cannot be cancelled.");
        p.setStatus(PaymentPlanStatus.Cancelled);
        plans.save(p);
    }

    public List<Map<String, Object>> list(Long customerId, String status) {
        PaymentPlanStatus stFilter = null;
        if (status != null && !status.isBlank()) try { stFilter = PaymentPlanStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        final PaymentPlanStatus fs = stFilter;

        List<ArPaymentPlan> rows = plans.findAllByOrderByIdDesc().stream()
                .filter(p -> customerId == null || p.getCustomerId() == customerId)
                .filter(p -> fs == null || p.getStatus() == fs)
                .limit(500)
                .toList();

        Map<Long, Customer> custMap = new HashMap<>();
        customers.findAll().forEach(c -> custMap.put(c.getId(), c));

        List<Long> pids = rows.stream().map(ArPaymentPlan::getId).toList();
        Map<Long, List<ArPaymentPlanInstallment>> instByPlan = new HashMap<>();
        if (!pids.isEmpty()) {
            installments.findByPlanIdInOrderBySequenceAsc(pids)
                    .forEach(x -> instByPlan.computeIfAbsent(x.getPlanId(), k -> new ArrayList<>()).add(x));
        }

        Set<Long> txIds = new HashSet<>();
        rows.forEach(p -> txIds.addAll(parseIds(p.getTransactionIds())));
        Map<Long, String> txnNums = new HashMap<>();
        if (!txIds.isEmpty()) txns.findByIdIn(txIds).forEach(t -> txnNums.put(t.getId(), t.getNumber()));

        return rows.stream().map(p -> {
            Customer c = custMap.get(p.getCustomerId());
            List<ArPaymentPlanInstallment> myInst = instByPlan.getOrDefault(p.getId(), List.of());
            List<Map<String, Object>> txViews = parseIds(p.getTransactionIds()).stream()
                    .map(tid -> Map.<String, Object>of("id", tid, "number", Objects.toString(txnNums.get(tid), "")))
                    .toList();
            List<Map<String, Object>> instViews = myInst.stream().map(x -> {
                Map<String, Object> im = new LinkedHashMap<>();
                im.put("id", x.getId());
                im.put("sequence", x.getSequence());
                im.put("dueDate", x.getDueDate());
                im.put("amount", x.getAmount());
                im.put("amountReceived", x.getAmountReceived());
                im.put("status", x.getStatus().name());
                return im;
            }).toList();

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("number", p.getNumber());
            m.put("customerId", p.getCustomerId());
            m.put("customerNumber", c == null ? "" : c.getNumber());
            m.put("customerName", c == null ? "" : c.getName());
            m.put("currency", p.getCurrency());
            m.put("totalAmount", p.getTotalAmount());
            m.put("status", p.getStatus().name());
            m.put("notes", p.getNotes());
            m.put("createdAt", p.getCreatedAt());
            m.put("isPromise", myInst.size() == 1);
            m.put("transactions", txViews);
            m.put("installments", instViews);
            return m;
        }).toList();
    }

    @Transactional
    public int evaluate(LocalDate asOfDate) {
        LocalDate asOf = asOfDate != null ? asOfDate : ArRules.today();
        int changed = 0;
        for (ArPaymentPlan plan : plans.findByStatus(PaymentPlanStatus.Active)) {
            List<ArPaymentPlanInstallment> inst = installments.findByPlanIdOrderBySequenceAsc(plan.getId());
            if (inst.isEmpty()) continue;

            List<ArReceipt> custRcts = receipts.findByCustomerIdAndStatus(plan.getCustomerId(), ArReceiptStatus.Confirmed).stream()
                    .filter(r -> !r.getReceiptDate().isAfter(asOf) && r.getCurrency().equalsIgnoreCase(plan.getCurrency()))
                    .sorted(Comparator.comparing(ArReceipt::getReceiptDate).thenComparingLong(ArReceipt::getId))
                    .toList();
            List<LocalDate> rDates = new ArrayList<>();
            List<BigDecimal> rLeft = new ArrayList<>();
            for (ArReceipt r : custRcts) {
                rDates.add(r.getReceiptDate());
                rLeft.add(r.getAmount());
            }

            LocalDate createdDate = LocalDate.ofInstant(plan.getCreatedAt(), ZoneOffset.UTC);
            LocalDate start = createdDate.isBefore(inst.get(0).getDueDate().minusDays(30))
                    ? createdDate : inst.get(0).getDueDate().minusDays(30);

            for (ArPaymentPlanInstallment x : inst) {
                BigDecimal need = x.getAmount();
                BigDecimal got = BigDecimal.ZERO;
                for (int k = 0; k < rLeft.size() && need.compareTo(BigDecimal.ZERO) > 0; k++) {
                    if (rDates.get(k).isBefore(start) || rLeft.get(k).compareTo(BigDecimal.ZERO) <= 0) continue;
                    BigDecimal take = need.min(rLeft.get(k));
                    rLeft.set(k, rLeft.get(k).subtract(take));
                    need = need.subtract(take);
                    got = got.add(take);
                }
                InstallmentStatus status = need.compareTo(new BigDecimal("0.004")) <= 0 ? InstallmentStatus.Paid
                        : (x.getDueDate().isBefore(asOf) ? InstallmentStatus.Missed : InstallmentStatus.Due);
                if (x.getAmountReceived().compareTo(got) != 0 || x.getStatus() != status) {
                    x.setAmountReceived(got);
                    x.setStatus(status);
                    installments.save(x);
                    changed++;
                }
                start = x.getDueDate();
            }

            boolean anyMissed = inst.stream().anyMatch(x -> x.getStatus() == InstallmentStatus.Missed);
            boolean allPaid = inst.stream().allMatch(x -> x.getStatus() == InstallmentStatus.Paid);
            PaymentPlanStatus next = anyMissed ? PaymentPlanStatus.Broken : (allPaid ? PaymentPlanStatus.Completed : PaymentPlanStatus.Active);
            if (next != plan.getStatus()) {
                plan.setStatus(next);
                plans.save(plan);
                changed++;
            }
        }
        return changed;
    }
}
