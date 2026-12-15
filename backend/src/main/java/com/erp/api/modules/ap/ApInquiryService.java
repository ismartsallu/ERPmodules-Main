package com.erp.api.modules.ap;

import com.erp.api.modules.org.OperatingUnit;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.po.Supplier;
import com.erp.api.modules.po.SupplierRepository;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ApInquiryService {
    public static final List<String> BUCKETS = List.of("Current", "1-30", "31-60", "61-90", "90+");

    private final ApInvoiceRepository invoices;
    private final ApPaymentRepository payments;
    private final ApInvoicePaymentRepository invPayments;
    private final ApPrepaymentApplicationRepository prepApps;
    private final SupplierRepository suppliers;
    private final OperatingUnitRepository ous;
    private final AccessService access;

    public ApInquiryService(
            ApInvoiceRepository invoices,
            ApPaymentRepository payments,
            ApInvoicePaymentRepository invPayments,
            ApPrepaymentApplicationRepository prepApps,
            SupplierRepository suppliers,
            OperatingUnitRepository ous,
            AccessService access
    ) {
        this.invoices = invoices;
        this.payments = payments;
        this.invPayments = invPayments;
        this.prepApps = prepApps;
        this.suppliers = suppliers;
        this.ous = ous;
        this.access = access;
    }

    public record ApOpenInvoice(long supplierId, String number, LocalDate due, BigDecimal open) {}
    public record ApStatementLine(LocalDate date, String type, String reference, String description,
                                  BigDecimal debit, BigDecimal credit, BigDecimal balance) {}
    public record StatementResult(BigDecimal opening, List<ApStatementLine> lines, BigDecimal closing) {}

    public LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    public List<Long> visibleOus(Long ouId) {
        if (ouId != null) {
            access.ensure(ApPerm.VIEW, ScopeType.OperatingUnit, ouId);
            return List.of(ouId);
        }
        List<Long> visible = access.visibleOus(ApPerm.VIEW);
        List<Long> out = visible == null ? ous.findAll().stream().map(OperatingUnit::getId).toList() : visible;
        if (out.isEmpty()) throw new ForbiddenException();
        return out;
    }

    public List<ApOpenInvoice> openInvoices(List<Long> ouIds, LocalDate asOf, Long supplierId) {
        if (ouIds.isEmpty()) return List.of();
        return invoices.findByOperatingUnitIdInAndStatus(ouIds, ApInvoiceStatus.Validated).stream()
                .filter(i -> !i.getGlDate().isAfter(asOf))
                .filter(i -> supplierId == null || i.getSupplierId() == supplierId)
                .map(i -> {
                    BigDecimal open = ApRules.round2(ApRules.openBalance(i).multiply(i.getRate()));
                    return new ApOpenInvoice(i.getSupplierId(), i.getNumber(), i.getDueDate() != null ? i.getDueDate() : i.getGlDate(), open);
                })
                .filter(o -> o.open().compareTo(BigDecimal.ZERO) != 0)
                .toList();
    }

    public static int bucketOf(LocalDate due, LocalDate asOf) {
        long days = ChronoUnit.DAYS.between(due, asOf);
        if (days <= 0) return 0;
        if (days <= 30) return 1;
        if (days <= 60) return 2;
        if (days <= 90) return 3;
        return 4;
    }

    public Map<String, Object> aging(Long ouId, LocalDate asOfDate, Long supplierId) {
        LocalDate asOf = asOfDate != null ? asOfDate : today();
        List<Long> ouIds = visibleOus(ouId);
        List<ApOpenInvoice> open = openInvoices(ouIds, asOf, supplierId);
        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));

        Map<Long, BigDecimal[]> bySup = new LinkedHashMap<>();
        for (ApOpenInvoice o : open) {
            BigDecimal[] b = bySup.computeIfAbsent(o.supplierId(), k -> zeroBuckets());
            int idx = bucketOf(o.due(), asOf);
            b[idx] = b[idx].add(o.open());
        }

        List<Map<String, Object>> rows = bySup.entrySet().stream()
                .map(e -> {
                    Supplier s = supMap.get(e.getKey());
                    BigDecimal[] b = e.getValue();
                    BigDecimal tot = sumBuckets(b);
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("supplierId", e.getKey());
                    m.put("supplierNumber", s == null ? null : s.getNumber());
                    m.put("supplierName", s == null ? "" : s.getName());
                    m.put("buckets", b);
                    m.put("total", tot);
                    return m;
                })
                .sorted(Comparator.comparing(m -> String.valueOf(m.get("supplierName"))))
                .toList();

        BigDecimal[] totals = zeroBuckets();
        for (Map<String, Object> r : rows) {
            BigDecimal[] b = (BigDecimal[]) r.get("buckets");
            for (int i = 0; i < 5; i++) totals[i] = totals[i].add(b[i]);
        }

        return Map.of(
                "asOf", asOf,
                "buckets", BUCKETS,
                "rows", rows,
                "totals", Map.of("buckets", totals, "total", sumBuckets(totals))
        );
    }

    public Map<String, Object> supplierBalance(long supplierId) {
        Supplier sup = suppliers.findById(supplierId).orElseThrow(() -> new DomainException("Supplier not found."));
        List<Long> ouIds = visibleOus(null);
        LocalDate td = today();
        List<ApOpenInvoice> open = openInvoices(ouIds, td, supplierId);
        BigDecimal balance = open.stream().map(ApOpenInvoice::open).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overdue = open.stream().filter(o -> o.due().isBefore(td)).map(ApOpenInvoice::open)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of(
                "supplierId", supplierId,
                "number", sup.getNumber(),
                "name", sup.getName(),
                "balance", balance,
                "overdue", overdue,
                "openInvoices", open.size()
        );
    }

    public StatementResult buildStatement(List<Long> ouIds, long supplierId, LocalDate from, LocalDate to) {
        record Ev(LocalDate date, int order, String type, String ref, String desc, BigDecimal signed) {}
        List<Ev> events = new ArrayList<>();
        Set<Long> ouSet = new HashSet<>(ouIds);

        Map<Long, ApInvoice> allInvs = new HashMap<>();
        invoices.findByOperatingUnitIdInAndStatus(ouIds, ApInvoiceStatus.Validated).stream()
                .filter(i -> i.getSupplierId() == supplierId && !i.getGlDate().isAfter(to))
                .forEach(i -> {
                    allInvs.put(i.getId(), i);
                    events.add(new Ev(
                            i.getGlDate(), 0,
                            i.getType() == ApInvoiceType.Standard ? "Invoice" : i.getType().name(),
                            i.getNumber(), i.getSupplierInvoiceNumber(),
                            ApRules.round2(i.getAmount().multiply(i.getRate()))
                    ));
                });

        // Look up all supplier invoices regardless of GL date > to for rate mapping on prepayments/payments
        Map<Long, ApInvoice> invById = new HashMap<>();
        invoices.findAll().stream().filter(i -> i.getSupplierId() == supplierId).forEach(i -> invById.put(i.getId(), i));

        List<ApPayment> pays = payments.findBySupplierIdAndOperatingUnitIdInOrderByPaymentDateDescIdDesc(supplierId, ouIds).stream()
                .filter(p -> p.getStatus() != ApPaymentDocStatus.Voided && !p.getPaymentDate().isAfter(to))
                .toList();
        for (ApPayment p : pays) {
            BigDecimal sum = BigDecimal.ZERO;
            for (ApInvoicePayment ip : invPayments.findByPaymentIdOrderByIdAsc(p.getId())) {
                ApInvoice inv = invById.get(ip.getInvoiceId());
                if (inv == null) continue;
                BigDecimal gross = ip.getAmountPaid().add(ip.getWhtWithheld()).add(ip.getDiscountTaken());
                sum = sum.add(ApRules.round2(gross.multiply(inv.getRate())));
            }
            events.add(new Ev(p.getPaymentDate(), 1, "Payment", p.getNumber(), "", sum.negate()));
        }

        for (ApPrepaymentApplication a : prepApps.findAll()) {
            ApInvoice target = invById.get(a.getInvoiceId());
            if (target == null || !ouSet.contains(target.getOperatingUnitId()) || a.getGlDate().isAfter(to)) continue;
            ApInvoice pre = invById.get(a.getPrepaymentId());
            String preNum = pre == null ? "" : pre.getNumber();
            events.add(new Ev(a.getGlDate(), 1, "Prepayment applied", preNum, "",
                    ApRules.round2(a.getAmount().multiply(target.getRate())).negate()));
        }

        BigDecimal opening = events.stream().filter(e -> e.date().isBefore(from)).map(Ev::signed)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal running = opening;
        List<ApStatementLine> lines = new ArrayList<>();
        for (Ev e : events.stream().filter(ev -> !ev.date().isBefore(from))
                .sorted(Comparator.comparing(Ev::date).thenComparingInt(Ev::order).thenComparing(Ev::ref))
                .toList()) {
            running = running.add(e.signed());
            BigDecimal dr = e.signed().signum() < 0 ? e.signed().negate() : BigDecimal.ZERO;
            BigDecimal cr = e.signed().signum() > 0 ? e.signed() : BigDecimal.ZERO;
            lines.add(new ApStatementLine(e.date(), e.type(), e.ref(), e.desc(), dr, cr, running));
        }
        return new StatementResult(opening, lines, running);
    }

    public Map<String, Object> supplierStatement(long supplierId, LocalDate fromDate, LocalDate toDate) {
        Supplier sup = suppliers.findById(supplierId).orElseThrow(() -> new DomainException("Supplier not found."));
        LocalDate from = fromDate != null ? fromDate : LocalDate.of(1900, 1, 1);
        LocalDate to = toDate != null ? toDate : today();
        List<Long> ouIds = visibleOus(null);
        StatementResult res = buildStatement(ouIds, supplierId, from, to);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("supplierId", supplierId);
        out.put("number", sup.getNumber());
        out.put("name", sup.getName());
        out.put("from", fromDate);
        out.put("to", to);
        out.put("opening", res.opening());
        out.put("lines", res.lines());
        out.put("closing", res.closing());
        return out;
    }

    public List<Map<String, Object>> paymentHistory(long supplierId, LocalDate from, LocalDate to) {
        if (!suppliers.existsById(supplierId)) throw new DomainException("Supplier not found.");
        List<Long> ouIds = visibleOus(null);
        List<ApPayment> rows = payments.findBySupplierIdAndOperatingUnitIdInOrderByPaymentDateDescIdDesc(supplierId, ouIds).stream()
                .filter(p -> from == null || !p.getPaymentDate().isBefore(from))
                .filter(p -> to == null || !p.getPaymentDate().isAfter(to))
                .limit(500)
                .toList();

        List<Long> payIds = rows.stream().map(ApPayment::getId).toList();
        List<ApInvoicePayment> links = payIds.isEmpty() ? List.of() : invPayments.findByPaymentIdIn(payIds);
        Set<Long> invIds = new HashSet<>();
        links.forEach(l -> invIds.add(l.getInvoiceId()));
        Map<Long, ApInvoice> invMap = new HashMap<>();
        if (!invIds.isEmpty()) invoices.findAllById(invIds).forEach(i -> invMap.put(i.getId(), i));

        return rows.stream().map(p -> {
            List<Map<String, Object>> applied = links.stream()
                    .filter(l -> l.getPaymentId() == p.getId())
                    .map(l -> {
                        ApInvoice i = invMap.get(l.getInvoiceId());
                        Map<String, Object> am = new LinkedHashMap<>();
                        am.put("invoiceId", l.getInvoiceId());
                        am.put("number", i == null ? "" : i.getNumber());
                        am.put("supplierInvoiceNumber", i == null ? "" : i.getSupplierInvoiceNumber());
                        am.put("amountPaid", l.getAmountPaid());
                        am.put("whtWithheld", l.getWhtWithheld());
                        am.put("discountTaken", l.getDiscountTaken());
                        return am;
                    }).toList();

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("number", p.getNumber());
            m.put("paymentDate", p.getPaymentDate());
            m.put("method", p.getMethod().name());
            m.put("status", p.getStatus().name());
            m.put("currency", p.getCurrency());
            m.put("rate", p.getRate());
            m.put("amount", p.getAmount());
            m.put("bankAccountId", p.getBankAccountId());
            m.put("operatingUnitId", p.getOperatingUnitId());
            m.put("batchId", p.getBatchId());
            m.put("chequeNumber", p.getChequeNumber());
            m.put("invoices", applied);
            return m;
        }).toList();
    }

    private static BigDecimal[] zeroBuckets() {
        return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    }

    private static BigDecimal sumBuckets(BigDecimal[] b) {
        return b[0].add(b[1]).add(b[2]).add(b[3]).add(b[4]);
    }
}
