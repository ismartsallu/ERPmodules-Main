package com.erp.api.modules.ar;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.AppUser;
import com.erp.api.modules.platform.AppUserRepository;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class CollectionService {
    public record ActivityInput(
            long customerId, Long transactionId, CollectionActivityType type,
            String notes, String contactName, String outcome, LocalDate followUpDate
    ) {}

    public record CollectorInput(Long collectorUserId) {}

    private final CollectionActivityRepository activities;
    private final CustomerRepository customers;
    private final ArTransactionRepository txns;
    private final ArDisputeRepository disputes;
    private final ArPaymentPlanRepository plans;
    private final AppUserRepository users;
    private final ArCashCore core;
    private final AccessService access;
    private final CurrentUser currentUser;

    public CollectionService(
            CollectionActivityRepository activities,
            CustomerRepository customers,
            ArTransactionRepository txns,
            ArDisputeRepository disputes,
            ArPaymentPlanRepository plans,
            AppUserRepository users,
            ArCashCore core,
            AccessService access,
            CurrentUser currentUser
    ) {
        this.activities = activities;
        this.customers = customers;
        this.txns = txns;
        this.disputes = disputes;
        this.plans = plans;
        this.users = users;
        this.core = core;
        this.access = access;
        this.currentUser = currentUser;
    }

    @Transactional
    public CollectionActivity log(ActivityInput i) {
        Customer cu = customers.findById(i.customerId()).orElseThrow(() -> new DomainException("Customer not found."));
        if (i.transactionId() != null) {
            ArTransaction t = txns.findById(i.transactionId()).orElseThrow(() -> new DomainException("Transaction not found."));
            if (t.getCustomerId() != cu.getId()) throw new DomainException("The transaction belongs to another customer.");
            access.ensure(ArPerm.COLLECTIONS, ScopeType.OperatingUnit, t.getOperatingUnitId());
        }
        CollectionActivity a = new CollectionActivity();
        a.setCustomerId(cu.getId());
        a.setTransactionId(i.transactionId());
        a.setType(i.type() == null ? CollectionActivityType.Note : i.type());
        a.setNotes(i.notes().trim());
        a.setContactName(clean(i.contactName()));
        a.setOutcome(clean(i.outcome()));
        a.setFollowUpDate(i.followUpDate());
        a.setCollectorUserId(currentUser.getId() != null ? currentUser.getId() : cu.getCollectorUserId());
        return activities.save(a);
    }

    @Transactional
    public CollectionActivity markDone(long id) {
        CollectionActivity a = activities.findById(id).orElseThrow(() -> new DomainException("Activity not found."));
        a.setFollowUpDone(true);
        return activities.save(a);
    }

    public List<Map<String, Object>> list(Long customerId, Long collectorUserId, Boolean openFollowUps, LocalDate dueBy, int take) {
        int limit = Math.max(1, Math.min(500, take));
        Map<Long, Customer> custMap = new HashMap<>();
        customers.findAll().forEach(c -> custMap.put(c.getId(), c));
        Map<Long, String> userNames = userNameMap();

        return activities.findAllByOrderByIdDesc().stream()
                .filter(a -> customerId == null || a.getCustomerId() == customerId)
                .filter(a -> collectorUserId == null || Objects.equals(a.getCollectorUserId(), collectorUserId))
                .filter(a -> !Boolean.TRUE.equals(openFollowUps) || (a.getFollowUpDate() != null && !a.isFollowUpDone()))
                .filter(a -> dueBy == null || (a.getFollowUpDate() != null && !a.getFollowUpDate().isAfter(dueBy)))
                .limit(limit)
                .map(a -> {
                    Customer c = custMap.get(a.getCustomerId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", a.getId());
                    m.put("customerId", a.getCustomerId());
                    m.put("customerNumber", c == null ? "" : c.getNumber());
                    m.put("customerName", c == null ? "" : c.getName());
                    m.put("transactionId", a.getTransactionId());
                    m.put("type", a.getType().name());
                    m.put("notes", a.getNotes());
                    m.put("contactName", a.getContactName());
                    m.put("outcome", a.getOutcome());
                    m.put("followUpDate", a.getFollowUpDate());
                    m.put("followUpDone", a.isFollowUpDone());
                    m.put("collectorUserId", a.getCollectorUserId());
                    m.put("collectorName", a.getCollectorUserId() == null ? null : userNames.get(a.getCollectorUserId()));
                    m.put("createdAt", a.getCreatedAt());
                    return m;
                }).toList();
    }

    @Transactional
    public void setCollector(long customerId, Long userId) {
        Customer c = customers.findById(customerId).orElseThrow(() -> new DomainException("Customer not found."));
        if (userId != null && !users.existsById(userId)) throw new DomainException("User not found.");
        c.setCollectorUserId(userId);
        customers.save(c);
    }

    public List<Map<String, Object>> collectors() {
        return users.findAll().stream()
                .sorted(Comparator.comparing(AppUser::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(u -> Map.<String, Object>of("id", u.getId(), "name", displayName(u)))
                .toList();
    }

    public List<Map<String, Object>> worklist(Long collectorUserId, Long ouId, LocalDate asOfDate) {
        LocalDate asOf = asOfDate != null ? asOfDate : ArRules.today();
        List<Long> ouIds = core.visibleOus(ArPerm.VIEW, ouId);

        Map<Long, Customer> custMap = new HashMap<>();
        customers.findAll().forEach(c -> custMap.put(c.getId(), c));

        Map<Long, List<ArTransaction>> itemsByCust = new HashMap<>();
        for (ArTransaction t : txns.findByOperatingUnitIdInAndStatus(ouIds, ArTransactionStatus.Complete)) {
            if (t.getAmountDue().compareTo(BigDecimal.ZERO) > 0 && t.getDueDate() != null && t.getDueDate().isBefore(asOf)) {
                Customer c = custMap.get(t.getCustomerId());
                if (c != null && (collectorUserId == null || Objects.equals(c.getCollectorUserId(), collectorUserId))) {
                    itemsByCust.computeIfAbsent(t.getCustomerId(), k -> new ArrayList<>()).add(t);
                }
            }
        }
        if (itemsByCust.isEmpty()) return List.of();

        Set<Long> custIds = itemsByCust.keySet();
        Map<Long, List<CollectionActivity>> actsByCust = new HashMap<>();
        activities.findByCustomerIdIn(custIds).forEach(a -> actsByCust.computeIfAbsent(a.getCustomerId(), k -> new ArrayList<>()).add(a));
        Map<Long, List<ArPaymentPlan>> plansByCust = new HashMap<>();
        plans.findByCustomerIdIn(custIds).forEach(p -> plansByCust.computeIfAbsent(p.getCustomerId(), k -> new ArrayList<>()).add(p));

        Map<Long, ArTransaction> allTxns = new HashMap<>();
        txns.findAll().forEach(t -> allTxns.put(t.getId(), t));
        Map<Long, List<ArDispute>> disputesByCust = new HashMap<>();
        for (ArDispute d : disputes.findByStatus(ArDisputeStatus.Open)) {
            ArTransaction t = allTxns.get(d.getTransactionId());
            if (t != null && custIds.contains(t.getCustomerId())) {
                disputesByCust.computeIfAbsent(t.getCustomerId(), k -> new ArrayList<>()).add(d);
            }
        }

        Map<Long, String> userNames = userNameMap();
        record WorkRow(long customerId, BigDecimal overdue, int count, int oldestDays) {}
        List<WorkRow> sorted = new ArrayList<>();
        for (Map.Entry<Long, List<ArTransaction>> e : itemsByCust.entrySet()) {
            BigDecimal ov = BigDecimal.ZERO;
            int oldest = 0;
            for (ArTransaction t : e.getValue()) {
                ov = ov.add(ArRules.functionalDue(t));
                int days = (int) ChronoUnit.DAYS.between(t.getDueDate(), asOf);
                if (days > oldest) oldest = days;
            }
            sorted.add(new WorkRow(e.getKey(), ov, e.getValue().size(), oldest));
        }
        sorted.sort(Comparator.comparing(WorkRow::overdue).reversed());

        return sorted.stream().map(w -> {
            Customer c = custMap.get(w.customerId());
            List<CollectionActivity> mine = actsByCust.getOrDefault(w.customerId(), List.of());
            CollectionActivity last = mine.stream().max(Comparator.comparing(CollectionActivity::getCreatedAt)).orElse(null);
            LocalDate nextFollowUp = mine.stream()
                    .filter(a -> a.getFollowUpDate() != null && !a.isFollowUpDone())
                    .map(CollectionActivity::getFollowUpDate)
                    .min(LocalDate::compareTo).orElse(null);
            List<ArPaymentPlan> myPlans = plansByCust.getOrDefault(w.customerId(), List.of());
            ArPaymentPlan activePlan = myPlans.stream()
                    .filter(p -> p.getStatus() == PaymentPlanStatus.Active)
                    .max(Comparator.comparingLong(ArPaymentPlan::getId)).orElse(null);
            long broken = myPlans.stream().filter(p -> p.getStatus() == PaymentPlanStatus.Broken).count();
            List<ArDispute> myDisp = disputesByCust.getOrDefault(w.customerId(), List.of());
            BigDecimal dispAmt = myDisp.stream().map(ArDispute::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("customerId", c.getId());
            m.put("customerNumber", c.getNumber());
            m.put("customerName", c.getName());
            m.put("collectorUserId", c.getCollectorUserId());
            m.put("collectorName", c.getCollectorUserId() == null ? null : userNames.get(c.getCollectorUserId()));
            m.put("overdue", w.overdue());
            m.put("overdueItems", w.count());
            m.put("oldestDaysOverdue", w.oldestDays());
            m.put("lastActivity", last == null ? null : Map.of("type", last.getType().name(), "date", last.getCreatedAt(), "notes", last.getNotes()));
            m.put("nextFollowUp", nextFollowUp);
            m.put("openDisputes", myDisp.size());
            m.put("disputedAmount", dispAmt);
            m.put("activePlan", activePlan == null ? null : Map.of("id", activePlan.getId(), "number", activePlan.getNumber()));
            m.put("brokenPromises", broken);
            return m;
        }).toList();
    }

    private Map<Long, String> userNameMap() {
        Map<Long, String> map = new HashMap<>();
        users.findAll().forEach(u -> map.put(u.getId(), displayName(u)));
        return map;
    }

    private static String displayName(AppUser u) {
        if (u.getFullName() != null && !u.getFullName().isBlank()) return u.getFullName();
        if (u.getEmail() != null && !u.getEmail().isBlank()) return u.getEmail();
        return Objects.toString(u.getUserName(), "");
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
