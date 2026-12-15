package com.erp.api.modules.demo;

import com.erp.api.modules.gl.*;
import com.erp.api.modules.tax.TaxDirection;
import com.erp.api.modules.tax.TaxService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Component
public class JournalsDemoStep implements DemoStep {
    private record Party(String name, String vat) {}
    private record JLineSpec(String acc, BigDecimal dr, BigDecimal cr) {}

    private static final List<Party> CUSTOMERS = List.of(
            new Party("Riyadh Mega Mart", "300210345600003"),
            new Party("Jeddah Retail Group", "300455667700003"),
            new Party("Eastern Contracting Co.", "300887766500003"),
            new Party("Najd Building Supplies", "300112233400003"),
            new Party("Al Faisaliah Hospitality", "300998877600003")
    );

    private static final List<Party> SUPPLIERS = List.of(
            new Party("Arabian Packaging Co.", "300334455600003"),
            new Party("Dammam Logistics Co.", "300667788900003"),
            new Party("Hamdan Electrical Trading", "300556677800003"),
            new Party("Saudi Industrial Supplies", "300778899000003")
    );

    private final JournalService journalSvc;
    private final JournalRepository journalsRepo;
    private final RecurringJournalRepository recurringRepo;
    private final RecurringJournalLineRepository recurringLinesRepo;
    private final TaxService taxSvc;

    public JournalsDemoStep(
            JournalService journalSvc,
            JournalRepository journalsRepo,
            RecurringJournalRepository recurringRepo,
            RecurringJournalLineRepository recurringLinesRepo,
            TaxService taxSvc
    ) {
        this.journalSvc = journalSvc;
        this.journalsRepo = journalsRepo;
        this.recurringRepo = recurringRepo;
        this.recurringLinesRepo = recurringLinesRepo;
        this.taxSvc = taxSvc;
    }

    @Override
    public int order() {
        return 70;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.users.get("accountant@demo.local"));
        Random rnd = new Random(2026);
        int[] arNo = {0};
        int[] apNo = {0};
        BigDecimal[] arBacklog = {new BigDecimal("3450000")};
        BigDecimal[] apBacklog = {new BigDecimal("1850000")};
        BigDecimal[] monthNet = {BigDecimal.ZERO};

        List<JLineSpec> openingLines = new ArrayList<>();
        Map<String, BigDecimal> drMap = new LinkedHashMap<>();
        drMap.put("11020", new BigDecimal("9000000"));
        drMap.put("11030", new BigDecimal("3000000"));
        drMap.put("11010", new BigDecimal("150000"));
        drMap.put("12010", arBacklog[0]);
        drMap.put("13010", new BigDecimal("6200000"));
        drMap.put("140.14010", new BigDecimal("5400000"));
        drMap.put("100.14020", new BigDecimal("1800000"));
        drMap.put("12020", new BigDecimal("420000"));

        Map<String, BigDecimal> crMap = new LinkedHashMap<>();
        crMap.put("14090", new BigDecimal("2100000"));
        crMap.put("21010", apBacklog[0]);
        crMap.put("21020", new BigDecimal("310000"));
        crMap.put("22010", new BigDecimal("520000"));
        crMap.put("23010", new BigDecimal("4000000"));
        crMap.put("31010", new BigDecimal("15000000"));

        BigDecimal drSum = drMap.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal crSum = crMap.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal plug = drSum.subtract(crSum);

        drMap.forEach((k, v) -> openingLines.add(new JLineSpec(k, v, BigDecimal.ZERO)));
        crMap.forEach((k, v) -> openingLines.add(new JLineSpec(k, BigDecimal.ZERO, v)));
        openingLines.add(new JLineSpec("31020", BigDecimal.ZERO, plug));

        post(c, c.d(1, 1), "Opening balances FY2026", JournalSources.OPENING, "OPENING", openingLines, false, "SAR", null, null);

        RecurringJournal rent = new RecurringJournal();
        rent.setLedgerId(c.ledgerId);
        rent.setName("Monthly rent - HQ, warehouse, Jeddah");
        rent.setDescription("Rent for Riyadh HQ, Riyadh warehouse and Jeddah branch");
        rent.setCategoryCode("RENT");
        rent.setCurrency("SAR");
        rent = recurringRepo.save(rent);

        List<JLineSpec> rentSpecs = List.of(
                new JLineSpec("100.52020", new BigDecimal("60000"), BigDecimal.ZERO),
                new JLineSpec("140.52020", new BigDecimal("35000"), BigDecimal.ZERO),
                new JLineSpec("200.52020", new BigDecimal("25000"), BigDecimal.ZERO),
                new JLineSpec("11020", BigDecimal.ZERO, new BigDecimal("120000"))
        );
        int lineNum = 0;
        for (JLineSpec s : rentSpecs) {
            RecurringJournalLine rl = new RecurringJournalLine();
            rl.setRecurringJournalId(rent.getId());
            rl.setLineNum(++lineNum);
            rl.setCodeCombinationId(c.acc(s.acc()));
            rl.setEnteredDr(s.dr());
            rl.setEnteredCr(s.cr());
            recurringLinesRepo.save(rl);
        }

        DateTimeFormatter monthLongFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
        DateTimeFormatter monthShortFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

        for (int m = 1; m <= 10; m++) {
            BigDecimal arStart = arBacklog[0];
            BigDecimal apStart = apBacklog[0];
            monthNet[0] = BigDecimal.ZERO;

            Journal rj = journalSvc.generateRecurring(rent.getId(), c.periodByMonth.get(m), c.d(m, 1));
            if (m < 10) {
                rj.setStatus(JournalStatus.Approved);
                journalsRepo.save(rj);
                journalSvc.post(rj.getId());
            }

            sale(c, rnd, m, 5, m % 2 == 0 ? "200" : "130", arNo, arBacklog, monthNet);
            bill(c, rnd, c.d(m, 8), "Stock purchase", "PURCHASES",
                    List.of(Map.entry("13010", rndAmt(rnd, 900_000, 1_900_000))), null, apNo, apBacklog);

            if (m == 3 || m == 6 || m == 9) {
                BigDecimal amt = BigDecimal.valueOf(m == 6 ? 2_000_000L : m == 3 ? 1_500_000L : 1_000_000L);
                post(c, c.d(m, 10), "Fund transfer Al Rajhi to Saudi National Bank", JournalSources.MANUAL, "BANKING",
                        List.of(new JLineSpec("11030", amt, BigDecimal.ZERO), new JLineSpec("11020", BigDecimal.ZERO, amt)),
                        false, "SAR", null, null);
            }
            if (m == 8) {
                BigDecimal impAmt = new BigDecimal("185000");
                post(c, c.d(8, 12), "Import invoice SZ-88213 - Shenzhen Brightwave Ltd (USD 185,000)", JournalSources.PAYABLES, "PURCHASES",
                        List.of(new JLineSpec("13010", impAmt, BigDecimal.ZERO), new JLineSpec("21010", BigDecimal.ZERO, impAmt)),
                        false, "USD", "AP", "SZ-88213");
                apBacklog[0] = apBacklog[0].add(impAmt.multiply(new BigDecimal("3.75")));
            }
            if (m % 2 == 1) {
                bill(c, rnd, c.d(m, 15), "Electricity and water", "UTILITIES", List.of(
                        Map.entry("100.52030", rndAmt(rnd, 18_000, 21_500)),
                        Map.entry("200.52030", rndAmt(rnd, 7_000, 9_000))
                ), 2, apNo, apBacklog);
            }
            if (m == 3 || m == 6 || m == 9) {
                bill(c, rnd, c.d(m, 16), m == 3 ? "Ramadan campaign - media and outdoor" : "Marketing campaign", "PURCHASES",
                        List.of(Map.entry("130.52050", BigDecimal.valueOf(m == 3 ? 85_000L : 40_000L))), 0, apNo, apBacklog);
            }
            if (m == 2 || m == 5 || m == 8) {
                bill(c, rnd, c.d(m, 16), "Audit and advisory fees", "PURCHASES",
                        List.of(Map.entry("100.52070", new BigDecimal("25000"))), 3, apNo, apBacklog);
            }
            if (m == 4 || m == 7) {
                bill(c, rnd, c.d(m, 17), "Office supplies and stationery", "PURCHASES",
                        List.of(Map.entry("100.52060", rndAmt(rnd, 8_000, 10_000))), 3, apNo, apBacklog);
            }
            if (m == 4 || m == 8) {
                bill(c, rnd, c.d(m, 17), "Sales team travel", "PURCHASES",
                        List.of(Map.entry("130.52080", rndAmt(rnd, 13_000, 15_000))), 1, apNo, apBacklog);
            }
            if (m % 2 == 0) {
                sale(c, rnd, m, 18, "130", arNo, arBacklog, monthNet);
            }

            BigDecimal coll = round100(arStart.multiply(new BigDecimal("0.95")));
            arBacklog[0] = arBacklog[0].subtract(coll);
            post(c, c.d(m, 20), String.format("Customer receipts - SARIE batch %02d/2026", m), JournalSources.RECEIVABLES, "BANKING",
                    List.of(new JLineSpec("11020", coll, BigDecimal.ZERO), new JLineSpec("12010", BigDecimal.ZERO, coll)),
                    false, "SAR", null, null);
            if (m % 2 == 0) {
                apBacklog[0] = apBacklog[0].subtract(apStart);
                post(c, c.d(m, 22), String.format("Supplier payment run %02d/2026", m), JournalSources.PAYABLES, "BANKING",
                        List.of(new JLineSpec("21010", apStart, BigDecimal.ZERO), new JLineSpec("11020", BigDecimal.ZERO, apStart)),
                        false, "SAR", null, null);
            }

            BigDecimal s100 = new BigDecimal("250000").add(rndAmt(rnd, -3_000, 3_000));
            BigDecimal s130 = new BigDecimal("120000").add(rndAmt(rnd, -2_000, 2_000));
            BigDecimal s140 = new BigDecimal("60000").add(rndAmt(rnd, -1_000, 1_000));
            BigDecimal gosi = s100.add(s130).add(s140).multiply(new BigDecimal("0.1")).setScale(0, RoundingMode.HALF_UP);
            post(c, c.d(m, 25), "Payroll " + c.d(m, 1).format(monthLongFmt), JournalSources.PAYROLL, "PAYROLL",
                    List.of(
                            new JLineSpec("100.52010", s100, BigDecimal.ZERO),
                            new JLineSpec("130.52010", s130, BigDecimal.ZERO),
                            new JLineSpec("140.52010", s140, BigDecimal.ZERO),
                            new JLineSpec("100.52015", gosi, BigDecimal.ZERO),
                            new JLineSpec("11020", BigDecimal.ZERO, s100.add(s130).add(s140).add(gosi))
                    ), false, "SAR", null, null);

            BigDecimal cogs = monthNet[0].multiply(new BigDecimal("0.72")).setScale(0, RoundingMode.HALF_UP);
            post(c, c.d(m, 28), "Cost of goods sold " + c.d(m, 1).format(monthShortFmt), JournalSources.INVENTORY, "SALES",
                    List.of(new JLineSpec("140.51010", cogs, BigDecimal.ZERO), new JLineSpec("13010", BigDecimal.ZERO, cogs)),
                    false, "SAR", null, null);
            post(c, c.d(m, 28), "Depreciation " + c.d(m, 1).format(monthShortFmt), JournalSources.MANUAL, "DEPRECIATION",
                    List.of(new JLineSpec("100.52040", new BigDecimal("45500"), BigDecimal.ZERO), new JLineSpec("14090", BigDecimal.ZERO, new BigDecimal("45500"))),
                    false, "SAR", null, null);

            if (m == 9) {
                post(c, c.d(9, 30), "Accrual - audit fee and utilities (auto-reverses)", JournalSources.MANUAL, "ACCRUAL",
                        List.of(
                                new JLineSpec("100.52070", new BigDecimal("120000"), BigDecimal.ZERO),
                                new JLineSpec("100.52030", new BigDecimal("60000"), BigDecimal.ZERO),
                                new JLineSpec("21020", BigDecimal.ZERO, new BigDecimal("180000"))
                        ), true, "SAR", null, null);
            }
        }

        journalSvc.autoReverse(c.periodByMonth.get(10), true);
    }

    private static BigDecimal rndAmt(Random rnd, int min, int max) {
        int val = min + rnd.nextInt(max - min);
        return BigDecimal.valueOf(Math.round(val / 100.0) * 100L);
    }

    private static BigDecimal round100(BigDecimal v) {
        return BigDecimal.valueOf(Math.round(v.doubleValue() / 100.0) * 100L);
    }

    private Journal post(
            DemoContext c, LocalDate d, String name, String source, String cat,
            List<JLineSpec> lines, boolean autoReverse, String cur, String mod, String ref
    ) {
        List<JournalService.JournalLineInput> ls = new ArrayList<>();
        for (JLineSpec l : lines) {
            ls.add(new JournalService.JournalLineInput(c.acc(l.acc()), l.dr(), l.cr()));
        }
        return journalSvc.createAndPost(new JournalService.JournalInput(
                c.ledgerId, name, null, source, cat, c.periodByMonth.get(d.getMonthValue()), d,
                cur, null, null, autoReverse, ls, mod, ref
        ));
    }

    private void sale(
            DemoContext c, Random rnd, int m, int day, String cc,
            int[] arNo, BigDecimal[] arBacklog, BigDecimal[] monthNet
    ) {
        Party cust = CUSTOMERS.get(rnd.nextInt(CUSTOMERS.size()));
        LocalDate d = c.d(m, day);
        BigDecimal net = rndAmt(rnd, 1_100_000, 2_600_000);
        TaxService.CalcResult t = taxSvc.calculate("VAT15", d, net, false);
        String no = String.format("ARINV-2026-%06d", ++arNo[0]);
        Journal j = post(c, d, "Sales invoice " + no + " - " + cust.name(), JournalSources.RECEIVABLES, "SALES",
                List.of(
                        new JLineSpec("12010", net.add(t.tax()), BigDecimal.ZERO),
                        new JLineSpec(cc + ".41010", BigDecimal.ZERO, net),
                        new JLineSpec("22010", BigDecimal.ZERO, t.tax())
                ), false, "SAR", "AR", no);
        taxSvc.record(new TaxService.TaxLineRecord(
                "AR", "AR_INVOICE", j.getId(), "1", "VAT15", TaxDirection.Output, d,
                t.taxable(), t.tax(), BigDecimal.ZERO, "SAR", cust.name(), cust.vat()
        ));
        arBacklog[0] = arBacklog[0].add(net).add(t.tax());
        monthNet[0] = monthNet[0].add(net);
    }

    private void bill(
            DemoContext c, Random rnd, LocalDate d, String what, String cat,
            List<Map.Entry<String, BigDecimal>> debits, Integer supplierIdx,
            int[] apNo, BigDecimal[] apBacklog
    ) {
        Party sup = SUPPLIERS.get(supplierIdx != null ? supplierIdx : rnd.nextInt(SUPPLIERS.size()));
        BigDecimal net = debits.stream().map(Map.Entry::getValue).reduce(BigDecimal.ZERO, BigDecimal::add);
        TaxService.CalcResult t = taxSvc.calculate("VAT15", d, net, false);
        String no = String.format("APINV-2026-%06d", ++apNo[0]);
        List<JLineSpec> lines = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> de : debits) {
            lines.add(new JLineSpec(de.getKey(), de.getValue(), BigDecimal.ZERO));
        }
        lines.add(new JLineSpec("12030", t.tax(), BigDecimal.ZERO));
        lines.add(new JLineSpec("21010", BigDecimal.ZERO, net.add(t.tax())));
        Journal j = post(c, d, what + " - " + sup.name() + " (" + no + ")", JournalSources.PAYABLES, cat, lines, false, "SAR", "AP", no);
        taxSvc.record(new TaxService.TaxLineRecord(
                "AP", "AP_INVOICE", j.getId(), "1", "VAT15", TaxDirection.Input, d,
                t.taxable(), t.tax(), t.recoverable(), "SAR", sup.name(), sup.vat()
        ));
        apBacklog[0] = apBacklog[0].add(net).add(t.tax());
    }
}
