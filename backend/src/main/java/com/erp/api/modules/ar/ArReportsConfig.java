package com.erp.api.modules.ar;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.reports.*;
import com.erp.api.shared.DomainException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Configuration
public class ArReportsConfig {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);

    private static Long parseId(Map<String, String> a, String key) {
        String s = a.get(key);
        if (s == null || s.isBlank()) return null;
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static LocalDate optDate(Map<String, String> a, String key) {
        String s = a.get(key);
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s.trim()); }
        catch (Exception e) { throw new DomainException(key + " must be a valid YYYY-MM-DD date."); }
    }

    private static LocalDate reqDate(Map<String, String> a, String key, String label) {
        LocalDate d = optDate(a, key);
        if (d == null) throw new DomainException(label + " is required.");
        return d;
    }

    @Bean
    public ErpReport arAgingReport(ArOpenService openSvc, ArCashCore core) {
        return new ErpReport() {
            @Override public String code() { return "AR_AGING"; }
            @Override public String title() { return "AR aging"; }
            @Override public String module() { return "Receivables"; }
            @Override public String permission() { return ArPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("ou", "Operating unit", ParamType.Select, false, "/api/org/operating-units"),
                        new ReportParameter("asOf", "As of date", ParamType.Date, true),
                        new ReportParameter("customer", "Customer id", ParamType.Number, false)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<Long> ous = core.visibleOus(ArPerm.VIEW, parseId(args, "ou"));
                LocalDate asOf = reqDate(args, "asOf", "As of date");
                List<ArOpenService.AgingRow> data = openSvc.agingRows(ous, asOf, parseId(args, "customer"));
                List<Object[]> rows = new ArrayList<>();
                BigDecimal[] tot = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
                BigDecimal unappTot = BigDecimal.ZERO;
                for (ArOpenService.AgingRow r : data) {
                    for (int i = 0; i < 6; i++) tot[i] = tot[i].add(r.buckets()[i]);
                    unappTot = unappTot.add(r.unapplied());
                    rows.add(new Object[]{
                            r.customerNumber(), r.customerName(),
                            r.buckets()[0], r.buckets()[1], r.buckets()[2], r.buckets()[3], r.buckets()[4], r.buckets()[5],
                            r.total(), r.unapplied().negate(), r.net()
                    });
                }
                BigDecimal grand = tot[0].add(tot[1]).add(tot[2]).add(tot[3]).add(tot[4]).add(tot[5]);
                rows.add(new Object[]{
                        "Total", null, tot[0], tot[1], tot[2], tot[3], tot[4], tot[5],
                        grand, unappTot.negate(), grand.subtract(unappTot)
                });
                return new ReportResult(List.of(
                        new ReportColumn("number", "Customer no."),
                        new ReportColumn("name", "Customer"),
                        new ReportColumn("current", "Current", "number"),
                        new ReportColumn("d1_30", "1-30", "number"),
                        new ReportColumn("d31_60", "31-60", "number"),
                        new ReportColumn("d61_90", "61-90", "number"),
                        new ReportColumn("d91_180", "91-180", "number"),
                        new ReportColumn("d180", "180+", "number"),
                        new ReportColumn("total", "Total", "number"),
                        new ReportColumn("unapplied", "Unapplied receipts", "number"),
                        new ReportColumn("net", "Net", "number")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport arReceiptRegisterReport(ArReceiptRepository receipts, CustomerRepository customers,
                                             BankAccountRepository banks, ArCashCore core) {
        return new ErpReport() {
            @Override public String code() { return "AR_RECEIPT_REGISTER"; }
            @Override public String title() { return "Receipt register"; }
            @Override public String module() { return "Receivables"; }
            @Override public String permission() { return ArPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("ou", "Operating unit", ParamType.Select, false, "/api/org/operating-units"),
                        new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<Long> ous = core.visibleOus(ArPerm.VIEW, parseId(args, "ou"));
                LocalDate from = reqDate(args, "from", "From date");
                LocalDate to = reqDate(args, "to", "To date");
                Map<Long, String> custs = new HashMap<>();
                customers.findAll().forEach(c -> custs.put(c.getId(), c.getName()));
                Map<Long, String> bNames = new HashMap<>();
                banks.findAll().forEach(b -> bNames.put(b.getId(), b.getName()));

                List<Object[]> rows = receipts.findByOperatingUnitIdInOrderByReceiptDateDescIdDesc(ous).stream()
                        .filter(r -> !r.getReceiptDate().isBefore(from) && !r.getReceiptDate().isAfter(to))
                        .sorted(Comparator.comparing(ArReceipt::getReceiptDate).thenComparingLong(ArReceipt::getId))
                        .map(r -> new Object[]{
                                r.getNumber(), r.getReceiptDate(),
                                r.getCustomerId() == null ? "Unidentified" : custs.getOrDefault(r.getCustomerId(), ""),
                                bNames.getOrDefault(r.getBankAccountId(), ""),
                                r.getMethod().name(), r.getCurrency(), r.getAmount(), r.getAmountApplied(),
                                r.getAmount().subtract(r.getAmountApplied()), r.getReference(), r.getStatus().name()
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("number", "Receipt"),
                        new ReportColumn("date", "Date", "date"),
                        new ReportColumn("customer", "Customer"),
                        new ReportColumn("bank", "Bank account"),
                        new ReportColumn("method", "Method"),
                        new ReportColumn("currency", "Currency"),
                        new ReportColumn("amount", "Amount", "number"),
                        new ReportColumn("applied", "Applied", "number"),
                        new ReportColumn("unapplied", "Unapplied", "number"),
                        new ReportColumn("reference", "Reference"),
                        new ReportColumn("status", "Status")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport arTransactionRegisterReport(ArTransactionRepository txns, CustomerRepository customers, ArCashCore core) {
        return new ErpReport() {
            @Override public String code() { return "AR_TRANSACTION_REGISTER"; }
            @Override public String title() { return "AR transaction register"; }
            @Override public String module() { return "Receivables"; }
            @Override public String permission() { return ArPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true),
                        new ReportParameter("class", "Class (Invoice, CreditMemo, DebitMemo)", ParamType.Text, false),
                        new ReportParameter("customer", "Customer id", ParamType.Number, false)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<Long> ous = core.visibleOus(ArPerm.VIEW, null);
                LocalDate d1 = reqDate(args, "from", "From date");
                LocalDate d2 = reqDate(args, "to", "To date");
                ArTransactionClass clsFilter = null;
                String cs = args.get("class");
                if (cs != null && !cs.isBlank()) try { clsFilter = ArTransactionClass.valueOf(cs.trim()); } catch (IllegalArgumentException ignored) {}
                final ArTransactionClass fc = clsFilter;
                Long cid = parseId(args, "customer");

                Map<Long, Customer> custMap = new HashMap<>();
                customers.findAll().forEach(c -> custMap.put(c.getId(), c));

                List<Object[]> rows = txns.findByOperatingUnitIdInAndStatus(ous, ArTransactionStatus.Complete).stream()
                        .filter(t -> !t.getTransactionDate().isBefore(d1) && !t.getTransactionDate().isAfter(d2))
                        .filter(t -> fc == null || t.getTxnClass() == fc)
                        .filter(t -> cid == null || t.getCustomerId() == cid)
                        .sorted(Comparator.comparing(ArTransaction::getTransactionDate).thenComparing(ArTransaction::getNumber))
                        .limit(ReportRunner.MAX_ROWS + 1L)
                        .map(t -> {
                            Customer c = custMap.get(t.getCustomerId());
                            return new Object[]{
                                    t.getNumber(), t.getTxnClass().name(), t.getTransactionDate(),
                                    c == null ? "" : c.getNumber(), c == null ? "" : c.getName(),
                                    t.getCurrency(), t.getAmount().subtract(t.getTaxAmount()),
                                    t.getTaxAmount(), t.getAmount(), t.getAmountDue()
                            };
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("number", "Number"),
                        new ReportColumn("class", "Class"),
                        new ReportColumn("date", "Date", "date"),
                        new ReportColumn("customerNo", "Customer no."),
                        new ReportColumn("customer", "Customer"),
                        new ReportColumn("currency", "Currency"),
                        new ReportColumn("net", "Net", "number"),
                        new ReportColumn("tax", "VAT", "number"),
                        new ReportColumn("total", "Total", "number"),
                        new ReportColumn("due", "Amount due", "number")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport arCustomerListingReport(CustomerRepository customers) {
        return new ErpReport() {
            @Override public String code() { return "AR_CUSTOMER_LISTING"; }
            @Override public String title() { return "Customer listing"; }
            @Override public String module() { return "Receivables"; }
            @Override public String permission() { return ArPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("class", "Customer class", ParamType.Text, false),
                        new ReportParameter("active", "Active only (true / false)", ParamType.Text, false)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                String k = args.get("class");
                String aStr = args.get("active");
                Boolean active = aStr == null || aStr.isBlank() ? null
                        : ("true".equalsIgnoreCase(aStr.trim()) ? Boolean.TRUE
                        : ("false".equalsIgnoreCase(aStr.trim()) ? Boolean.FALSE : null));

                List<Object[]> rows = customers.findAllByOrderByNumberAsc().stream()
                        .filter(c -> k == null || k.isBlank() || Objects.equals(c.getCustomerClass(), k))
                        .filter(c -> active == null || c.isActive() == active)
                        .limit(ReportRunner.MAX_ROWS + 1L)
                        .map(c -> new Object[]{
                                c.getNumber(), c.getName(), c.getNameAr(), c.getType().name(),
                                c.getCustomerClass(), c.getVatNumber(), c.getCrNumber(), c.getCurrency(),
                                c.getCreditLimit(), c.isCreditHold() ? "Yes" : "No", c.isActive() ? "Yes" : "No"
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("number", "Number"),
                        new ReportColumn("name", "Name"),
                        new ReportColumn("nameAr", "Name (Arabic)"),
                        new ReportColumn("type", "Type"),
                        new ReportColumn("class", "Class"),
                        new ReportColumn("vat", "VAT number"),
                        new ReportColumn("cr", "CR number"),
                        new ReportColumn("currency", "Currency"),
                        new ReportColumn("limit", "Credit limit", "number"),
                        new ReportColumn("hold", "Credit hold"),
                        new ReportColumn("active", "Active")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport arReconciliationReport(ArOpenService openSvc) {
        return new ErpReport() {
            @Override public String code() { return "AR_RECONCILIATION"; }
            @Override public String title() { return "AR to GL reconciliation"; }
            @Override public String module() { return "Receivables"; }
            @Override public String permission() { return ArPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("ledger", "Ledger", ParamType.Select, true, "/api/org/ledgers"),
                        new ReportParameter("period", "Period id", ParamType.Number, true)
                );
            }

            @Override
            @SuppressWarnings("unchecked")
            public ReportResult run(Map<String, String> args) {
                Long ledger = parseId(args, "ledger");
                Long period = parseId(args, "period");
                if (ledger == null || period == null) throw new DomainException("Ledger and period are required.");
                Map<String, Object> rec = openSvc.reconcile(ledger, period);
                List<Object[]> rows = new ArrayList<>();
                for (Map<String, Object> a : (List<Map<String, Object>>) rec.get("receivables")) {
                    rows.add(new Object[]{"Receivable account", a.get("code"), a.get("subledger"),
                            a.get("revaluation"), a.get("glBalance"), a.get("difference")});
                }
                for (Map<String, Object> a : (List<Map<String, Object>>) rec.get("unapplied")) {
                    rows.add(new Object[]{"Unapplied cash account", a.get("code"), a.get("receipts"),
                            BigDecimal.ZERO, a.get("glBalance"), a.get("difference")});
                }
                Map<String, Object> drafts = (Map<String, Object>) rec.get("drafts");
                rows.add(new Object[]{"Draft transactions (count / amount)", String.valueOf(drafts.get("count")),
                        drafts.get("amount"), null, null, null});
                Map<String, Object> unposted = (Map<String, Object>) rec.get("unposted");
                rows.add(new Object[]{"Complete without journal (count / amount)", String.valueOf(unposted.get("count")),
                        unposted.get("amount"), null, null, null});
                return new ReportResult(List.of(
                        new ReportColumn("section", "Section"),
                        new ReportColumn("account", "Account"),
                        new ReportColumn("subledger", "Sub-ledger", "number"),
                        new ReportColumn("reval", "Revaluation", "number"),
                        new ReportColumn("gl", "GL balance", "number"),
                        new ReportColumn("diff", "Difference", "number")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport arDunningHistoryReport(
            DunningLetterRepository letters, DunningRunRepository runs,
            CustomerRepository customers, DunningLevelRepository levels, ArCashCore core
    ) {
        return new ErpReport() {
            @Override public String code() { return "AR_DUNNING_HISTORY"; }
            @Override public String title() { return "Dunning history"; }
            @Override public String module() { return "Receivables"; }
            @Override public String permission() { return ArPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("from", "Run as-of from", ParamType.Date, false),
                        new ReportParameter("to", "Run as-of to", ParamType.Date, false),
                        new ReportParameter("customer", "Customer id", ParamType.Number, false)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                core.visibleOus(ArPerm.VIEW, null);
                LocalDate from = optDate(args, "from");
                LocalDate to = optDate(args, "to");
                Long cid = parseId(args, "customer");

                Map<Long, DunningRun> runMap = new HashMap<>();
                runs.findAll().forEach(r -> runMap.put(r.getId(), r));
                Map<Long, Customer> custMap = new HashMap<>();
                customers.findAll().forEach(c -> custMap.put(c.getId(), c));
                Map<Long, DunningLevel> lvlMap = new HashMap<>();
                levels.findAll().forEach(lv -> lvlMap.put(lv.getId(), lv));

                record Row(DunningLetter l, DunningRun r, Customer c, DunningLevel lv) {}
                List<Object[]> rows = letters.findAll().stream()
                        .map(l -> new Row(l, runMap.get(l.getRunId()), custMap.get(l.getCustomerId()), lvlMap.get(l.getLevelId())))
                        .filter(x -> x.r != null && x.c != null && x.lv != null)
                        .filter(x -> from == null || !x.r.getAsOfDate().isBefore(from))
                        .filter(x -> to == null || !x.r.getAsOfDate().isAfter(to))
                        .filter(x -> cid == null || x.l.getCustomerId() == cid)
                        .sorted(Comparator.comparing((Row x) -> x.r.getAsOfDate()).reversed()
                                .thenComparing(x -> x.c.getName()))
                        .limit(ReportRunner.MAX_ROWS + 1L)
                        .map(x -> new Object[]{
                                x.r.getNumber(), x.r.getAsOfDate(), x.c.getNumber(), x.c.getName(),
                                x.lv.getName(), x.l.getOverdueAmount(), x.l.getStatus().name(),
                                x.l.getSentAt() == null ? null : TS_FMT.format(x.l.getSentAt()), x.l.getSkipReason()
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("run", "Run"),
                        new ReportColumn("asOf", "As of", "date"),
                        new ReportColumn("customerNo", "Customer no."),
                        new ReportColumn("customer", "Customer"),
                        new ReportColumn("level", "Level"),
                        new ReportColumn("amount", "Overdue", "number"),
                        new ReportColumn("status", "Status"),
                        new ReportColumn("sentAt", "Sent at"),
                        new ReportColumn("reason", "Skip reason")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport arDisputesReport(
            ArDisputeRepository disputes, ArTransactionRepository txns,
            CustomerRepository customers, ArCashCore core
    ) {
        return new ErpReport() {
            @Override public String code() { return "AR_DISPUTES"; }
            @Override public String title() { return "Disputes"; }
            @Override public String module() { return "Receivables"; }
            @Override public String permission() { return ArPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("status", "Status (Open, Resolved, Rejected)", ParamType.Text, false),
                        new ReportParameter("customer", "Customer id", ParamType.Number, false)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                Set<Long> ous = new HashSet<>(core.visibleOus(ArPerm.VIEW, null));
                ArDisputeStatus stFilter = null;
                String stStr = args.get("status");
                if (stStr != null && !stStr.isBlank()) try { stFilter = ArDisputeStatus.valueOf(stStr.trim()); } catch (IllegalArgumentException ignored) {}
                final ArDisputeStatus fs = stFilter;
                Long cid = parseId(args, "customer");

                Map<Long, ArTransaction> txnMap = new HashMap<>();
                txns.findAll().forEach(t -> txnMap.put(t.getId(), t));
                Map<Long, Customer> custMap = new HashMap<>();
                customers.findAll().forEach(c -> custMap.put(c.getId(), c));

                List<Object[]> rows = disputes.findAllByOrderByIdDesc().stream()
                        .filter(d -> {
                            ArTransaction t = txnMap.get(d.getTransactionId());
                            return t != null && ous.contains(t.getOperatingUnitId())
                                    && (fs == null || d.getStatus() == fs)
                                    && (cid == null || t.getCustomerId() == cid);
                        })
                        .limit(ReportRunner.MAX_ROWS + 1L)
                        .map(d -> {
                            ArTransaction t = txnMap.get(d.getTransactionId());
                            Customer c = custMap.get(t.getCustomerId());
                            return new Object[]{
                                    c == null ? "" : c.getNumber(), c == null ? "" : c.getName(),
                                    t.getNumber(), t.getCurrency(), d.getAmount(), d.getCategory(),
                                    d.getReason(), d.getStatus().name(), d.getResolution(),
                                    LocalDate.ofInstant(d.getCreatedAt(), ZoneOffset.UTC)
                            };
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("customerNo", "Customer no."),
                        new ReportColumn("customer", "Customer"),
                        new ReportColumn("invoice", "Invoice"),
                        new ReportColumn("currency", "Currency"),
                        new ReportColumn("amount", "Disputed", "number"),
                        new ReportColumn("category", "Category"),
                        new ReportColumn("reason", "Reason"),
                        new ReportColumn("status", "Status"),
                        new ReportColumn("resolution", "Resolution"),
                        new ReportColumn("opened", "Opened", "date")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport arCollectorWorklistReport(CollectionService svc) {
        return new ErpReport() {
            @Override public String code() { return "AR_COLLECTOR_WORKLIST"; }
            @Override public String title() { return "Collector worklist"; }
            @Override public String module() { return "Receivables"; }
            @Override public String permission() { return ArPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("collector", "Collector user id", ParamType.Number, false),
                        new ReportParameter("asOf", "As of date", ParamType.Date, false)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                Long collector = parseId(args, "collector");
                LocalDate asOf = optDate(args, "asOf");
                List<Object[]> rows = svc.worklist(collector, null, asOf).stream()
                        .map(m -> new Object[]{
                                m.get("customerNumber"), m.get("customerName"), m.get("collectorName"),
                                m.get("overdue"), m.get("oldestDaysOverdue"),
                                m.get("nextFollowUp") == null ? null : m.get("nextFollowUp").toString(),
                                m.get("openDisputes"), m.get("brokenPromises")
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("customerNo", "Customer no."),
                        new ReportColumn("customer", "Customer"),
                        new ReportColumn("collector", "Collector"),
                        new ReportColumn("overdue", "Overdue", "number"),
                        new ReportColumn("days", "Oldest days", "number"),
                        new ReportColumn("followUp", "Next follow-up"),
                        new ReportColumn("disputes", "Open disputes", "number"),
                        new ReportColumn("broken", "Broken promises", "number")
                ), rows);
            }
        };
    }
}
