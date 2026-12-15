package com.erp.api.modules.ap;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.org.*;
import com.erp.api.modules.po.Supplier;
import com.erp.api.modules.po.SupplierRepository;
import com.erp.api.modules.reports.*;
import com.erp.api.shared.DomainException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Configuration
public class ApReportsConfig {
    private static Long parseId(Map<String, String> a, String key) {
        String s = a.get(key);
        if (s == null || s.isBlank()) return null;
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static LocalDate requiredDate(Map<String, String> a, String key, String label) {
        String s = a.get(key);
        if (s == null || s.isBlank()) throw new DomainException(label + " is required.");
        try { return LocalDate.parse(s.trim()); }
        catch (Exception e) { throw new DomainException(label + " must be a valid YYYY-MM-DD date."); }
    }

    @Bean
    public ErpReport apAgingReport(ApInquiryService inq, SupplierRepository suppliers) {
        return new ErpReport() {
            @Override public String code() { return "AP_AGING"; }
            @Override public String title() { return "AP aging"; }
            @Override public String module() { return "Payables"; }
            @Override public String permission() { return ApPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("ou", "Operating unit", ParamType.Select, false, "/api/org/operating-units"),
                        new ReportParameter("asOf", "As of date", ParamType.Date, true)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<Long> ous = inq.visibleOus(parseId(args, "ou"));
                LocalDate asOf = requiredDate(args, "asOf", "As of date");
                List<ApInquiryService.ApOpenInvoice> open = inq.openInvoices(ous, asOf, null);
                Map<Long, Supplier> supMap = new HashMap<>();
                suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));

                Map<Long, BigDecimal[]> map = new LinkedHashMap<>();
                for (ApInquiryService.ApOpenInvoice o : open) {
                    BigDecimal[] b = map.computeIfAbsent(o.supplierId(), k -> zero5());
                    int idx = ApInquiryService.bucketOf(o.due(), asOf);
                    b[idx] = b[idx].add(o.open());
                }
                List<Map.Entry<Long, BigDecimal[]>> sorted = map.entrySet().stream()
                        .sorted(Comparator.comparing(e -> {
                            Supplier s = supMap.get(e.getKey());
                            return s == null ? "" : s.getName();
                        })).toList();

                List<Object[]> rows = new ArrayList<>();
                BigDecimal[] totals = zero5();
                for (Map.Entry<Long, BigDecimal[]> e : sorted) {
                    Supplier s = supMap.get(e.getKey());
                    BigDecimal[] b = e.getValue();
                    for (int i = 0; i < 5; i++) totals[i] = totals[i].add(b[i]);
                    rows.add(new Object[]{s == null ? null : s.getNumber(), s == null ? null : s.getName(),
                            b[0], b[1], b[2], b[3], b[4], sum5(b)});
                }
                rows.add(new Object[]{"Total", null, totals[0], totals[1], totals[2], totals[3], totals[4], sum5(totals)});
                return new ReportResult(List.of(
                        new ReportColumn("supplier", "Supplier no."),
                        new ReportColumn("name", "Supplier"),
                        new ReportColumn("current", "Current", "number"),
                        new ReportColumn("d1_30", "1-30", "number"),
                        new ReportColumn("d31_60", "31-60", "number"),
                        new ReportColumn("d61_90", "61-90", "number"),
                        new ReportColumn("d90", "90+", "number"),
                        new ReportColumn("total", "Total", "number")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport apSupplierStatementReport(ApInquiryService inq) {
        return new ErpReport() {
            @Override public String code() { return "AP_SUPPLIER_STATEMENT"; }
            @Override public String title() { return "Supplier statement"; }
            @Override public String module() { return "Payables"; }
            @Override public String permission() { return ApPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("supplier", "Supplier id", ParamType.Number, true),
                        new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                Long supId = parseId(args, "supplier");
                if (supId == null) throw new DomainException("Supplier id is required.");
                LocalDate from = requiredDate(args, "from", "From date");
                LocalDate to = requiredDate(args, "to", "To date");
                List<Long> ous = inq.visibleOus(null);
                ApInquiryService.StatementResult res = inq.buildStatement(ous, supId, from, to);

                List<Object[]> rows = new ArrayList<>();
                rows.add(new Object[]{from, "Opening balance", null, null, null, null, res.opening()});
                BigDecimal drTot = BigDecimal.ZERO, crTot = BigDecimal.ZERO;
                for (ApInquiryService.ApStatementLine l : res.lines()) {
                    drTot = drTot.add(l.debit());
                    crTot = crTot.add(l.credit());
                    rows.add(new Object[]{l.date(), l.type(), l.reference(), l.description(), l.debit(), l.credit(), l.balance()});
                }
                rows.add(new Object[]{to, "Closing balance", null, null, drTot, crTot, res.closing()});
                return new ReportResult(List.of(
                        new ReportColumn("date", "Date"),
                        new ReportColumn("type", "Type"),
                        new ReportColumn("reference", "Reference"),
                        new ReportColumn("description", "Description"),
                        new ReportColumn("debit", "Debit", "number"),
                        new ReportColumn("credit", "Credit", "number"),
                        new ReportColumn("balance", "Balance", "number")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport apUnaccountedReport(ApPeriodService apPeriods, ApInquiryService inq, OperatingUnitRepository ous) {
        return new ErpReport() {
            @Override public String code() { return "AP_UNACCOUNTED"; }
            @Override public String title() { return "Unaccounted AP transactions"; }
            @Override public String module() { return "Payables"; }
            @Override public String permission() { return ApPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("ledger", "Ledger id", ParamType.Number, true),
                        new ReportParameter("period", "Period id", ParamType.Number, true)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                Long ledgerId = parseId(args, "ledger");
                Long periodId = parseId(args, "period");
                if (ledgerId == null) throw new DomainException("Ledger id is required.");
                if (periodId == null) throw new DomainException("Period id is required.");
                ApPeriodService.LedgerAndPeriod lp = apPeriods.resolve(ledgerId, periodId);
                List<Long> visOus = inq.visibleOus(null);
                List<ApPeriodService.ApBlockingDoc> docs = apPeriods.blocking(
                        ledgerId, lp.period().getStartDate(), lp.period().getEndDate(), visOus);
                Map<Long, String> ouCodes = new HashMap<>();
                ous.findAll().forEach(o -> ouCodes.put(o.getId(), o.getCode()));
                List<Object[]> rows = docs.stream()
                        .map(d -> new Object[]{lp.period().getName(), d.type(), d.number(), d.status(),
                                d.glDate(), ouCodes.get(d.operatingUnitId()), d.reason()})
                        .toList();
                return new ReportResult(List.of(
                        new ReportColumn("period", "Period"),
                        new ReportColumn("type", "Type"),
                        new ReportColumn("number", "Number"),
                        new ReportColumn("status", "Status"),
                        new ReportColumn("glDate", "GL date"),
                        new ReportColumn("ou", "Operating unit"),
                        new ReportColumn("reason", "Reason")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport apInvoiceRegisterReport(ApInvoiceRepository invoices, SupplierRepository suppliers, ApInquiryService inq) {
        return new ErpReport() {
            @Override public String code() { return "AP_INVOICE_REGISTER"; }
            @Override public String title() { return "AP invoice register"; }
            @Override public String module() { return "Payables"; }
            @Override public String permission() { return ApPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("from", "GL date from", ParamType.Date, true),
                        new ReportParameter("to", "GL date to", ParamType.Date, true),
                        new ReportParameter("ou", "Operating unit", ParamType.Select, false, "/api/org/operating-units"),
                        new ReportParameter("status", "Status (Draft, Validated, Cancelled)", ParamType.Text)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                LocalDate from = requiredDate(args, "from", "GL date from");
                LocalDate to = requiredDate(args, "to", "GL date to");
                Set<Long> ouSet = new HashSet<>(inq.visibleOus(parseId(args, "ou")));
                String stRaw = args.get("status");
                ApInvoiceStatus stFilter = null;
                if (stRaw != null && !stRaw.isBlank()) {
                    try { stFilter = ApInvoiceStatus.valueOf(stRaw.trim()); }
                    catch (IllegalArgumentException e) { throw new DomainException("Status must be Draft, Validated or Cancelled."); }
                }
                final ApInvoiceStatus fs = stFilter;

                Map<Long, String> supNames = new HashMap<>();
                suppliers.findAll().forEach(s -> supNames.put(s.getId(), s.getName()));

                List<Object[]> rows = invoices.findAll().stream()
                        .filter(i -> ouSet.contains(i.getOperatingUnitId())
                                && !i.getGlDate().isBefore(from) && !i.getGlDate().isAfter(to)
                                && (fs == null || i.getStatus() == fs))
                        .sorted(Comparator.comparing(ApInvoice::getGlDate).thenComparing(ApInvoice::getNumber))
                        .limit(ReportRunner.MAX_ROWS)
                        .map(i -> new Object[]{
                                i.getNumber(), i.getSupplierInvoiceNumber(), supNames.get(i.getSupplierId()),
                                i.getType().name(), i.getInvoiceDate(), i.getGlDate(), i.getCurrency(), i.getRate(),
                                i.getAmount(), i.getAmount().multiply(i.getRate()), i.getTaxAmount(), i.getAmountPaid(),
                                i.getStatus().name(), i.getPaymentStatus().name()
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("number", "Voucher"),
                        new ReportColumn("supplierInvoice", "Supplier invoice"),
                        new ReportColumn("supplier", "Supplier"),
                        new ReportColumn("type", "Type"),
                        new ReportColumn("invoiceDate", "Invoice date"),
                        new ReportColumn("glDate", "GL date"),
                        new ReportColumn("currency", "Currency"),
                        new ReportColumn("rate", "Rate", "number"),
                        new ReportColumn("amount", "Amount", "number"),
                        new ReportColumn("functional", "Functional", "number"),
                        new ReportColumn("tax", "Tax", "number"),
                        new ReportColumn("paid", "Paid", "number"),
                        new ReportColumn("status", "Status"),
                        new ReportColumn("paymentStatus", "Payment status")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport apPaymentRegisterReport(ApPaymentRepository payments, SupplierRepository suppliers, ApInquiryService inq) {
        return new ErpReport() {
            @Override public String code() { return "AP_PAYMENT_REGISTER"; }
            @Override public String title() { return "AP payment register"; }
            @Override public String module() { return "Payables"; }
            @Override public String permission() { return ApPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("from", "Payment date from", ParamType.Date, true),
                        new ReportParameter("to", "Payment date to", ParamType.Date, true),
                        new ReportParameter("bankAccount", "Bank account id", ParamType.Number)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                LocalDate from = requiredDate(args, "from", "Payment date from");
                LocalDate to = requiredDate(args, "to", "Payment date to");
                Long bank = parseId(args, "bankAccount");
                List<Long> ouList = inq.visibleOus(null);
                Map<Long, String> supNames = new HashMap<>();
                suppliers.findAll().forEach(s -> supNames.put(s.getId(), s.getName()));

                List<ApPayment> matched = payments.findByOperatingUnitIdInOrderByPaymentDateDescIdDesc(ouList).stream()
                        .filter(p -> !p.getPaymentDate().isBefore(from) && !p.getPaymentDate().isAfter(to))
                        .filter(p -> bank == null || p.getBankAccountId() == bank)
                        .sorted(Comparator.comparing(ApPayment::getPaymentDate).thenComparing(ApPayment::getNumber))
                        .limit(ReportRunner.MAX_ROWS)
                        .toList();

                List<Object[]> rows = new ArrayList<>();
                BigDecimal fnSum = BigDecimal.ZERO;
                for (ApPayment p : matched) {
                    BigDecimal fn = p.getAmount().multiply(p.getRate());
                    fnSum = fnSum.add(fn);
                    rows.add(new Object[]{
                            p.getNumber(), p.getPaymentDate(), supNames.get(p.getSupplierId()), p.getMethod().name(),
                            p.getBankAccountId(), p.getChequeNumber(), p.getCurrency(), p.getRate(),
                            p.getAmount(), fn, p.getStatus().name()
                    });
                }
                rows.add(new Object[]{null, "Total", null, null, null, null, null, null, null, fnSum, null});
                return new ReportResult(List.of(
                        new ReportColumn("number", "Payment"),
                        new ReportColumn("date", "Date"),
                        new ReportColumn("supplier", "Supplier"),
                        new ReportColumn("method", "Method"),
                        new ReportColumn("bankAccount", "Bank account id"),
                        new ReportColumn("cheque", "Cheque no."),
                        new ReportColumn("currency", "Currency"),
                        new ReportColumn("rate", "Rate", "number"),
                        new ReportColumn("amount", "Amount", "number"),
                        new ReportColumn("functional", "Functional", "number"),
                        new ReportColumn("status", "Status")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport apWhtSummaryReport(
            ApPaymentRepository payments, ApInvoicePaymentRepository invPayments,
            ApInvoiceLineRepository invLines, SupplierRepository suppliers, ApInquiryService inq
    ) {
        return new ErpReport() {
            @Override public String code() { return "AP_WHT_SUMMARY"; }
            @Override public String title() { return "WHT withheld summary"; }
            @Override public String module() { return "Payables"; }
            @Override public String permission() { return ApPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("from", "Payment date from", ParamType.Date, true),
                        new ReportParameter("to", "Payment date to", ParamType.Date, true)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                LocalDate from = requiredDate(args, "from", "Payment date from");
                LocalDate to = requiredDate(args, "to", "Payment date to");
                List<Long> ouList = inq.visibleOus(null);

                List<ApPayment> matchedPays = payments.findByOperatingUnitIdInOrderByPaymentDateDescIdDesc(ouList).stream()
                        .filter(p -> p.getStatus() != ApPaymentDocStatus.Voided
                                && !p.getPaymentDate().isBefore(from) && !p.getPaymentDate().isAfter(to))
                        .toList();
                Map<Long, ApPayment> payMap = new HashMap<>();
                for (ApPayment p : matchedPays) payMap.put(p.getId(), p);
                if (payMap.isEmpty()) {
                    return new ReportResult(whtCols(), List.<Object[]>of(new Object[]{null, "Total", null, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)}));
                }

                List<ApInvoicePayment> ips = invPayments.findByPaymentIdIn(payMap.keySet()).stream()
                        .filter(ip -> ip.getWhtWithheld().compareTo(BigDecimal.ZERO) != 0)
                        .toList();
                Set<Long> invIds = new HashSet<>();
                ips.forEach(ip -> invIds.add(ip.getInvoiceId()));
                Map<Long, List<ApInvoiceLine>> linesByInv = new HashMap<>();
                if (!invIds.isEmpty()) {
                    for (ApInvoiceLine l : invLines.findByInvoiceIdIn(invIds)) {
                        if (l.getWhtAmount().compareTo(BigDecimal.ZERO) != 0) {
                            linesByInv.computeIfAbsent(l.getInvoiceId(), k -> new ArrayList<>()).add(l);
                        }
                    }
                }

                record Key(long supplierId, String code) {}
                Map<Key, BigDecimal> totals = new LinkedHashMap<>();
                for (ApInvoicePayment w : ips) {
                    long supId = payMap.get(w.getPaymentId()).getSupplierId();
                    List<ApInvoiceLine> parts = linesByInv.get(w.getInvoiceId());
                    BigDecimal lineTotal = parts == null ? BigDecimal.ZERO
                            : parts.stream().map(ApInvoiceLine::getWhtAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                    if (parts == null || lineTotal.compareTo(BigDecimal.ZERO) == 0) {
                        totals.merge(new Key(supId, "UNCODED"), w.getWhtWithheld(), BigDecimal::add);
                    } else {
                        for (ApInvoiceLine part : parts) {
                            String code = part.getWhtCode() == null ? "(none)" : part.getWhtCode();
                            BigDecimal share = w.getWhtWithheld().multiply(part.getWhtAmount()).divide(lineTotal, 6, RoundingMode.HALF_UP);
                            totals.merge(new Key(supId, code), share, BigDecimal::add);
                        }
                    }
                }

                Map<Long, Supplier> supMap = new HashMap<>();
                suppliers.findAll().forEach(s -> supMap.put(s.getId(), s));

                List<Map.Entry<Key, BigDecimal>> sorted = totals.entrySet().stream()
                        .sorted(Comparator.comparing((Map.Entry<Key, BigDecimal> e) -> {
                            Supplier s = supMap.get(e.getKey().supplierId());
                            return s == null ? "" : s.getName();
                        }).thenComparing(e -> e.getKey().code()))
                        .toList();

                List<Object[]> rows = new ArrayList<>();
                BigDecimal grand = BigDecimal.ZERO;
                for (Map.Entry<Key, BigDecimal> e : sorted) {
                    Supplier s = supMap.get(e.getKey().supplierId());
                    BigDecimal v = e.getValue().setScale(2, RoundingMode.HALF_UP);
                    grand = grand.add(e.getValue());
                    rows.add(new Object[]{s == null ? null : s.getNumber(), s == null ? null : s.getName(), e.getKey().code(), v});
                }
                rows.add(new Object[]{null, "Total", null, grand.setScale(2, RoundingMode.HALF_UP)});
                return new ReportResult(whtCols(), rows);
            }
        };
    }

    private static List<ReportColumn> whtCols() {
        return List.of(
                new ReportColumn("supplierNo", "Supplier no."),
                new ReportColumn("supplier", "Supplier"),
                new ReportColumn("whtCode", "WHT code"),
                new ReportColumn("withheld", "WHT withheld", "number")
        );
    }

    private static BigDecimal[] zero5() {
        return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    }

    private static BigDecimal sum5(BigDecimal[] b) {
        return b[0].add(b[1]).add(b[2]).add(b[3]).add(b[4]);
    }
}
