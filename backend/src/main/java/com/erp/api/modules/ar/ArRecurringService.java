package com.erp.api.modules.ar;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class ArRecurringService {
    public static final String SOURCE_CODE = "RECURRING";
    private static final DateTimeFormatter MMM_YYYY = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ROOT);

    public record RecurringLineInput(ArLineType type, Long itemId, String description,
                                     BigDecimal quantity, BigDecimal unitPrice, String taxCode, Long revenueAccountId) {}

    public record RecurringInput(String name, String contractReference, long operatingUnitId,
                                 long customerId, Long billToSiteId, String currency, Long paymentTermId,
                                 RecurringFrequency frequency, LocalDate startDate, LocalDate endDate,
                                 Integer maxOccurrences, String description, List<RecurringLineInput> lines) {}

    public record RecurringGenerateInput(LocalDate asOf, Long templateId) {}
    public record RecurringResult(long templateId, String name, int created, List<String> invoices, String error) {}

    private final ArRecurringTemplateRepository templates;
    private final ArRecurringTemplateLineRepository templateLines;
    private final CustomerRepository customers;
    private final CustomerSiteRepository sites;
    private final ArTransactionRepository txns;
    private final ArTransactionService txnSvc;
    private final ArCashCore core;
    private final AccessService access;
    private final TransactionTemplate requiresNewTx;

    public ArRecurringService(
            ArRecurringTemplateRepository templates,
            ArRecurringTemplateLineRepository templateLines,
            CustomerRepository customers,
            CustomerSiteRepository sites,
            ArTransactionRepository txns,
            ArTransactionService txnSvc,
            ArCashCore core,
            AccessService access,
            PlatformTransactionManager txManager
    ) {
        this.templates = templates;
        this.templateLines = templateLines;
        this.customers = customers;
        this.sites = sites;
        this.txns = txns;
        this.txnSvc = txnSvc;
        this.core = core;
        this.access = access;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public static int months(RecurringFrequency f) {
        return switch (f) {
            case Monthly -> 1;
            case Quarterly -> 3;
            case SemiAnnual -> 6;
            case Yearly -> 12;
        };
    }

    public static LocalDate nextRun(ArRecurringTemplate t, LocalDate run) {
        int step = months(t.getFrequency());
        int diff = (run.getYear() - t.getStartDate().getYear()) * 12 + run.getMonthValue() - t.getStartDate().getMonthValue();
        return t.getStartDate().plusMonths((long) step * (diff / step + 1));
    }

    public static String periodLabel(ArRecurringTemplate t, LocalDate run) {
        LocalDate last = nextRun(t, run).minusDays(1);
        String a = run.format(MMM_YYYY);
        return t.getFrequency() == RecurringFrequency.Monthly ? a : a + " - " + last.format(MMM_YYYY);
    }

    private static boolean finished(LocalDate endDate, Integer max, int count, LocalDate run) {
        return (endDate != null && run.isAfter(endDate)) || (max != null && count >= max);
    }

    @Transactional
    public ArRecurringTemplate save(RecurringInput i, Long id) {
        access.ensure(ArPerm.TXN_ENTER, ScopeType.OperatingUnit, i.operatingUnitId());
        ArRecurringTemplate t = id == null ? new ArRecurringTemplate()
                : templates.findById(id).orElseThrow(() -> new DomainException("Recurring template not found."));
        if (t.getStatus() == RecurringStatus.Ended) throw new DomainException("An ended template cannot be changed.");
        if (id != null && t.getGeneratedCount() > 0 && (t.getOperatingUnitId() != i.operatingUnitId()
                || t.getCustomerId() != i.customerId()
                || !Objects.equals(t.getStartDate(), i.startDate())
                || t.getFrequency() != i.frequency())) {
            throw new DomainException("Operating unit, customer, start date and frequency cannot be changed once invoices were generated.");
        }
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("Add at least one line.");
        if (i.endDate() != null && i.endDate().isBefore(i.startDate())) {
            throw new DomainException("The end date is before the start date.");
        }
        Customer cust = customers.findById(i.customerId()).orElseThrow(() -> new DomainException("Customer not found."));
        if (!cust.isActive()) throw new DomainException("Customer " + cust.getNumber() + " is inactive.");

        CustomerSite site = i.billToSiteId() != null
                ? sites.findByIdAndCustomerId(i.billToSiteId(), cust.getId()).orElse(null)
                : sites.findByCustomerIdAndIsActiveTrueOrderByCodeAsc(cust.getId()).stream()
                        .filter(s -> s.isBillTo() && s.getOperatingUnitId() == i.operatingUnitId())
                        .max(Comparator.comparing(CustomerSite::isPrimary).thenComparing(CustomerSite::getId, Comparator.reverseOrder()))
                        .orElse(null);
        if (site == null || !site.isBillTo() || site.getOperatingUnitId() != i.operatingUnitId()) {
            throw new DomainException("The customer has no bill-to site in this operating unit.");
        }

        t.setName(i.name().trim());
        t.setContractReference(clean(i.contractReference()));
        t.setOperatingUnitId(i.operatingUnitId());
        t.setCustomerId(cust.getId());
        t.setBillToSiteId(site.getId());
        t.setCurrency((i.currency() != null && !i.currency().isBlank() ? i.currency() : cust.getCurrency()).trim().toUpperCase(Locale.ROOT));
        t.setPaymentTermId(i.paymentTermId());
        t.setFrequency(i.frequency() == null ? RecurringFrequency.Monthly : i.frequency());
        t.setEndDate(i.endDate());
        t.setMaxOccurrences(i.maxOccurrences());
        t.setDescription(clean(i.description()));
        if (id == null) {
            t.setStartDate(i.startDate());
            t.setNextRunDate(i.startDate());
            t.setStatus(RecurringStatus.Active);
        } else if (t.getGeneratedCount() == 0) {
            t.setStartDate(i.startDate());
            t.setNextRunDate(i.startDate());
        }
        t = templates.saveAndFlush(t);

        templateLines.deleteByTemplateId(t.getId());
        templateLines.flush();
        for (int n = 0; n < i.lines().size(); n++) {
            RecurringLineInput li = i.lines().get(n);
            ArRecurringTemplateLine row = new ArRecurringTemplateLine();
            row.setTemplateId(t.getId());
            row.setLineNumber(n + 1);
            row.setType(li.type() == null ? ArLineType.Item : li.type());
            row.setItemId(li.itemId());
            row.setDescription(li.description().trim());
            row.setQuantity(li.quantity());
            row.setUnitPrice(li.unitPrice());
            row.setTaxCode(li.taxCode() == null || li.taxCode().isBlank() ? null : li.taxCode().trim().toUpperCase(Locale.ROOT));
            row.setRevenueAccountId(li.revenueAccountId());
            templateLines.save(row);
        }
        return t;
    }

    @Transactional
    public ArRecurringTemplate setStatus(long id, String action) {
        ArRecurringTemplate t = templates.findById(id).orElseThrow(() -> new DomainException("Recurring template not found."));
        access.ensure(ArPerm.TXN_ENTER, ScopeType.OperatingUnit, t.getOperatingUnitId());
        switch (action) {
            case "pause" -> {
                if (t.getStatus() != RecurringStatus.Active) throw new DomainException("Only an active template can be paused.");
                t.setStatus(RecurringStatus.Paused);
            }
            case "resume" -> {
                if (t.getStatus() != RecurringStatus.Paused) throw new DomainException("Only a paused template can be resumed.");
                t.setStatus(RecurringStatus.Active);
            }
            default -> {
                if (t.getStatus() == RecurringStatus.Ended) throw new DomainException("The template has already ended.");
                t.setStatus(RecurringStatus.Ended);
            }
        }
        return templates.save(t);
    }

    private Map<Long, BigDecimal> nets(List<Long> ids) {
        Map<Long, BigDecimal> out = new HashMap<>();
        if (ids.isEmpty()) return out;
        for (ArRecurringTemplateLine l : templateLines.findByTemplateIdIn(ids)) {
            out.merge(l.getTemplateId(), l.getQuantity().multiply(l.getUnitPrice()), BigDecimal::add);
        }
        out.replaceAll((k, v) -> ArRules.round2(v));
        return out;
    }

    public List<Map<String, Object>> list(String status, Long customerId) {
        Set<Long> ouSet = new HashSet<>(core.visibleOus(ArPerm.VIEW, null));
        RecurringStatus stFilter = null;
        if (status != null && !status.isBlank()) try { stFilter = RecurringStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        final RecurringStatus fs = stFilter;

        List<ArRecurringTemplate> rows = templates.findAllByOrderByStatusAscNextRunDateAscIdAsc().stream()
                .filter(t -> ouSet.contains(t.getOperatingUnitId()))
                .filter(t -> fs == null || t.getStatus() == fs)
                .filter(t -> customerId == null || t.getCustomerId() == customerId)
                .toList();

        Map<Long, Customer> custMap = new HashMap<>();
        customers.findAll().forEach(c -> custMap.put(c.getId(), c));
        Map<Long, BigDecimal> netMap = nets(rows.stream().map(ArRecurringTemplate::getId).toList());

        return rows.stream().map(t -> {
            Customer c = custMap.get(t.getCustomerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("name", t.getName());
            m.put("contractReference", t.getContractReference());
            m.put("ouId", t.getOperatingUnitId());
            m.put("customerId", t.getCustomerId());
            m.put("customerName", c == null ? "" : c.getName());
            m.put("customerNumber", c == null ? "" : c.getNumber());
            m.put("currency", t.getCurrency());
            m.put("frequency", t.getFrequency().name());
            m.put("startDate", t.getStartDate());
            m.put("endDate", t.getEndDate());
            m.put("maxOccurrences", t.getMaxOccurrences());
            m.put("nextRunDate", t.getNextRunDate());
            m.put("generatedCount", t.getGeneratedCount());
            m.put("status", t.getStatus().name());
            m.put("net", netMap.getOrDefault(t.getId(), BigDecimal.ZERO));
            return m;
        }).toList();
    }

    public Map<String, Object> detail(long id) {
        ArRecurringTemplate t = templates.findById(id).orElseThrow(() -> new DomainException("Recurring template not found."));
        access.ensure(ArPerm.VIEW, ScopeType.OperatingUnit, t.getOperatingUnitId());
        Customer cust = customers.findById(t.getCustomerId()).orElseThrow();
        List<ArRecurringTemplateLine> lines = templateLines.findByTemplateIdOrderByLineNumberAsc(id);
        List<ArTransaction> history = txns.findBySourceAndSourceIdOrderByTransactionDateDesc(SOURCE_CODE, id);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("name", t.getName());
        m.put("contractReference", t.getContractReference());
        m.put("ouId", t.getOperatingUnitId());
        m.put("customerId", t.getCustomerId());
        m.put("customerName", cust.getName());
        m.put("customerNumber", cust.getNumber());
        m.put("billToSiteId", t.getBillToSiteId());
        m.put("currency", t.getCurrency());
        m.put("paymentTermId", t.getPaymentTermId());
        m.put("frequency", t.getFrequency().name());
        m.put("startDate", t.getStartDate());
        m.put("endDate", t.getEndDate());
        m.put("maxOccurrences", t.getMaxOccurrences());
        m.put("nextRunDate", t.getNextRunDate());
        m.put("generatedCount", t.getGeneratedCount());
        m.put("status", t.getStatus().name());
        m.put("description", t.getDescription());
        m.put("lines", lines.stream().map(l -> {
            Map<String, Object> lm = new LinkedHashMap<>();
            lm.put("id", l.getId());
            lm.put("lineNumber", l.getLineNumber());
            lm.put("type", l.getType().name());
            lm.put("itemId", l.getItemId());
            lm.put("description", l.getDescription());
            lm.put("quantity", l.getQuantity());
            lm.put("unitPrice", l.getUnitPrice());
            lm.put("taxCode", l.getTaxCode());
            lm.put("revenueAccountId", l.getRevenueAccountId());
            return lm;
        }).toList());
        m.put("history", history.stream().map(x -> {
            Map<String, Object> hm = new LinkedHashMap<>();
            hm.put("id", x.getId());
            hm.put("number", x.getNumber());
            hm.put("transactionDate", x.getTransactionDate());
            hm.put("dueDate", x.getDueDate());
            hm.put("amount", x.getAmount());
            hm.put("amountDue", x.getAmountDue());
            hm.put("currency", x.getCurrency());
            hm.put("status", x.getStatus().name());
            hm.put("dueStatus", x.getDueStatus().name());
            hm.put("description", x.getDescription());
            return hm;
        }).toList());
        return m;
    }

    public List<Map<String, Object>> preview(LocalDate asOfDate) {
        LocalDate asOf = asOfDate != null ? asOfDate : ArRules.today();
        Set<Long> ouSet = new HashSet<>(core.visibleOus(ArPerm.VIEW, null));
        List<ArRecurringTemplate> active = templates
                .findByStatusAndNextRunDateLessThanEqualOrderByNextRunDateAscIdAsc(RecurringStatus.Active, asOf)
                .stream().filter(t -> ouSet.contains(t.getOperatingUnitId())).toList();

        Map<Long, String> custNames = new HashMap<>();
        customers.findAll().forEach(c -> custNames.put(c.getId(), c.getName()));
        Map<Long, BigDecimal> netMap = nets(active.stream().map(ArRecurringTemplate::getId).toList());

        List<Map<String, Object>> rows = new ArrayList<>();
        for (ArRecurringTemplate t : active) {
            LocalDate run = t.getNextRunDate();
            int count = t.getGeneratedCount();
            for (int g = 0; g < 36 && !run.isAfter(asOf) && !finished(t.getEndDate(), t.getMaxOccurrences(), count, run); g++) {
                rows.add(Map.of(
                        "templateId", t.getId(),
                        "name", t.getName(),
                        "customerName", custNames.getOrDefault(t.getCustomerId(), ""),
                        "runDate", run,
                        "period", periodLabel(t, run),
                        "currency", t.getCurrency(),
                        "net", netMap.getOrDefault(t.getId(), BigDecimal.ZERO)
                ));
                count++;
                run = nextRun(t, run);
            }
        }
        return rows;
    }

    public List<RecurringResult> generate(LocalDate asOfDate, Long onlyId) {
        LocalDate asOf = asOfDate != null ? asOfDate : ArRules.today();
        List<Long> ids = templates.findByStatusAndNextRunDateLessThanEqualOrderByNextRunDateAscIdAsc(RecurringStatus.Active, asOf)
                .stream()
                .filter(t -> onlyId == null || t.getId() == onlyId)
                .map(ArRecurringTemplate::getId)
                .toList();
        List<RecurringResult> results = new ArrayList<>();
        for (Long id : ids) results.add(generateOne(id, asOf));
        return results;
    }

    private RecurringResult generateOne(long id, LocalDate asOf) {
        List<String> created = new ArrayList<>();
        String name = "";
        String error = null;
        try {
            for (int guard = 0; guard < 36; guard++) {
                ArRecurringTemplate snap = templates.findById(id).orElse(null);
                if (snap == null) break;
                name = snap.getName();
                if (snap.getStatus() != RecurringStatus.Active || snap.getNextRunDate().isAfter(asOf)) break;

                String invNum = requiresNewTx.execute(status -> {
                    ArRecurringTemplate t = templates.findById(id).orElseThrow();
                    if (t.getStatus() != RecurringStatus.Active || t.getNextRunDate().isAfter(asOf)) return "__STOP__";
                    LocalDate run = t.getNextRunDate();
                    if (finished(t.getEndDate(), t.getMaxOccurrences(), t.getGeneratedCount(), run)) {
                        t.setStatus(RecurringStatus.Ended);
                        templates.save(t);
                        return "__STOP__";
                    }
                    String createdNum = null;
                    boolean exists = txns.existsBySourceAndSourceIdAndTransactionDateAndStatusNot(
                            SOURCE_CODE, id, run, ArTransactionStatus.Cancelled);
                    if (!exists) {
                        List<ArRecurringTemplateLine> lines = templateLines.findByTemplateIdOrderByLineNumberAsc(id);
                        String desc = t.getName() + " - billing period " + periodLabel(t, run)
                                + (t.getContractReference() == null ? "" : " (contract " + t.getContractReference() + ")");
                        List<ArTransactionService.ArTransactionLineInput> tLines = lines.stream()
                                .map(l -> new ArTransactionService.ArTransactionLineInput(
                                        l.getType(), l.getItemId(), l.getDescription(), l.getQuantity(),
                                        null, l.getUnitPrice(), l.getTaxCode(), l.getRevenueAccountId(),
                                        BigDecimal.ZERO, null
                                )).toList();
                        ArTransaction inv = txnSvc.createAndComplete(new ArTransactionService.ArTransactionInput(
                                ArTransactionClass.Invoice, t.getOperatingUnitId(), t.getCustomerId(),
                                t.getBillToSiteId(), null, run, null, run, t.getCurrency(), null,
                                t.getPaymentTermId(), null, null, null, null, desc,
                                tLines, SOURCE_CODE, t.getId()
                        ), false);
                        createdNum = inv.getNumber();
                        t.setGeneratedCount(t.getGeneratedCount() + 1);
                    }
                    LocalDate next = nextRun(t, run);
                    t.setNextRunDate(next);
                    if (finished(t.getEndDate(), t.getMaxOccurrences(), t.getGeneratedCount(), next)) {
                        t.setStatus(RecurringStatus.Ended);
                    }
                    templates.save(t);
                    return createdNum == null ? "" : createdNum;
                });

                if ("__STOP__".equals(invNum)) break;
                if (invNum != null && !invNum.isEmpty()) created.add(invNum);
            }
        } catch (Exception ex) {
            error = ex instanceof ForbiddenException ? "Not permitted for this operating unit."
                    : Objects.toString(ex.getMessage(), ex.getClass().getSimpleName());
        }
        return new RecurringResult(id, name, created.size(), created, error);
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
