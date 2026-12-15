package com.erp.api.modules.demo;

import com.erp.api.modules.gl.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

@Component
public class BudgetDemoStep implements DemoStep {
    private final BudgetVersionRepository versions;
    private final BudgetEntryService entries;
    private final BudgetControlRepository controls;
    private final EncumbranceService enc;

    public BudgetDemoStep(
            BudgetVersionRepository versions,
            BudgetEntryService entries,
            BudgetControlRepository controls,
            EncumbranceService enc
    ) {
        this.versions = versions;
        this.entries = entries;
        this.controls = controls;
        this.enc = enc;
    }

    @Override
    public int order() {
        return 80;
    }

    @Override
    public void run(DemoContext c) {
        BudgetVersion v = new BudgetVersion();
        v.setLedgerId(c.ledgerId);
        v.setName("FY2026 Original");
        v.setFiscalYear(2026);
        v.setCurrent(true);
        v = versions.save(v);
        c.budgetVersionId = v.getId();

        record Plan(String key, IntFunction<BigDecimal> amt) {}
        List<Plan> plan = List.of(
                new Plan("100.52010", m -> new BigDecimal("250000")),
                new Plan("130.52010", m -> new BigDecimal("120000")),
                new Plan("140.52010", m -> new BigDecimal("60000")),
                new Plan("100.52015", m -> new BigDecimal("43000")),
                new Plan("100.52020", m -> new BigDecimal("60000")),
                new Plan("140.52020", m -> new BigDecimal("35000")),
                new Plan("200.52020", m -> new BigDecimal("25000")),
                new Plan("100.52030", m -> new BigDecimal("10000")),
                new Plan("200.52030", m -> new BigDecimal("4000")),
                new Plan("130.52050", m -> BigDecimal.valueOf(m == 3 ? 60_000L : 30_000L)),
                new Plan("100.52060", m -> new BigDecimal("10000")),
                new Plan("100.52070", m -> new BigDecimal("8500")),
                new Plan("130.52080", m -> new BigDecimal("6000")),
                new Plan("100.52040", m -> new BigDecimal("45500")),
                new Plan("140.51010", m -> new BigDecimal("1700000"))
        );

        List<BudgetEntryService.EntryItem> items = new ArrayList<>();
        for (Plan p : plan) {
            long ccid = c.acc(p.key());
            for (int m = 1; m <= 12; m++) {
                items.add(new BudgetEntryService.EntryItem(ccid, c.periodByMonth.get(m), p.amt().apply(m), "FY2026 original budget"));
            }
        }
        entries.addEntries(v.getId(), items);

        addControl(c.ledgerId, v.getId(), "01.100.52020", BudgetControlType.Absolute, BudgetTimeBasis.YearToDate);
        addControl(c.ledgerId, v.getId(), "01.130.52050", BudgetControlType.Advisory, BudgetTimeBasis.Annual);
        addControl(c.ledgerId, v.getId(), "01.100.52060", BudgetControlType.Absolute, BudgetTimeBasis.Annual);

        c.actAs(c.users.get("buyer@demo.local"));
        long supplies = c.acc("100.52060");
        long marketing = c.acc("130.52050");
        enc.reserve(c.ledgerId, "PO", 5001L, c.d(10, 6), List.of(
                new EncumbranceService.EncLine("1", supplies, new BigDecimal("18500")),
                new EncumbranceService.EncLine("2", marketing, new BigDecimal("45000"))
        ));
        enc.reserve(c.ledgerId, "PO", 5002L, c.d(10, 12), List.of(
                new EncumbranceService.EncLine("1", marketing, new BigDecimal("90000"))
        ));
        enc.reserve(c.ledgerId, "PO", 5003L, c.d(10, 20), List.of(
                new EncumbranceService.EncLine("1", supplies, new BigDecimal("6200"))
        ));
        enc.relieve("PO", 5001L, "1", supplies, new BigDecimal("12000"), c.d(10, 20));
    }

    private void addControl(long ledgerId, long bvId, String prefix, BudgetControlType type, BudgetTimeBasis basis) {
        BudgetControl bc = new BudgetControl();
        bc.setLedgerId(ledgerId);
        bc.setBudgetVersionId(bvId);
        bc.setCodePrefix(prefix);
        bc.setControlType(type);
        bc.setTimeBasis(basis);
        controls.save(bc);
    }
}
