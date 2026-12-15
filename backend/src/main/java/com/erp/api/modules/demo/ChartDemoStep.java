package com.erp.api.modules.demo;

import com.erp.api.modules.gl.*;
import com.erp.api.modules.org.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Component
public class ChartDemoStep implements DemoStep {
    private record AcctLeaf(String val, String desc) {}
    private record AcctGroup(String val, String desc, AccountType type, List<AcctLeaf> kids) {}

    private static final List<AcctGroup> TREE = List.of(
            new AcctGroup("1000", "Assets", AccountType.Asset, List.of(
                    new AcctLeaf("11010", "Cash on Hand"), new AcctLeaf("11020", "Bank - Al Rajhi"),
                    new AcctLeaf("11030", "Bank - Saudi National Bank"), new AcctLeaf("12010", "Accounts Receivable"),
                    new AcctLeaf("12020", "Prepaid Expenses"), new AcctLeaf("12030", "VAT Input Recoverable"),
                    new AcctLeaf("12090", "Allowance for Doubtful Debts"), new AcctLeaf("13010", "Inventory"),
                    new AcctLeaf("14010", "Fixed Assets - Equipment"), new AcctLeaf("14020", "Fixed Assets - Vehicles"),
                    new AcctLeaf("14090", "Accumulated Depreciation")
            )),
            new AcctGroup("2000", "Liabilities", AccountType.Liability, List.of(
                    new AcctLeaf("21010", "Accounts Payable"), new AcctLeaf("21020", "Accrued Expenses"),
                    new AcctLeaf("22010", "VAT Payable"), new AcctLeaf("22020", "WHT Payable"),
                    new AcctLeaf("22030", "Salaries Payable"), new AcctLeaf("23010", "Bank Loan")
            )),
            new AcctGroup("3000", "Equity", AccountType.Equity, List.of(
                    new AcctLeaf("31010", "Share Capital"), new AcctLeaf("31020", "Retained Earnings")
            )),
            new AcctGroup("4000", "Revenue", AccountType.Revenue, List.of(
                    new AcctLeaf("41010", "Sales - Goods"), new AcctLeaf("41020", "Service Revenue"),
                    new AcctLeaf("41030", "FX Gain")
            )),
            new AcctGroup("5000", "Expenses", AccountType.Expense, List.of(
                    new AcctLeaf("51010", "Cost of Goods Sold"), new AcctLeaf("52010", "Salaries"),
                    new AcctLeaf("52015", "GOSI and Benefits"), new AcctLeaf("52020", "Rent"),
                    new AcctLeaf("52030", "Utilities"), new AcctLeaf("52040", "Depreciation"),
                    new AcctLeaf("52050", "Marketing"), new AcctLeaf("52060", "Office Supplies"),
                    new AcctLeaf("52070", "Professional Fees"), new AcctLeaf("52080", "Travel"),
                    new AcctLeaf("52090", "Bank Charges"), new AcctLeaf("52100", "FX Loss"),
                    new AcctLeaf("52110", "Bad Debt Expense"), new AcctLeaf("53010", "Inventory Variance")
            ))
    );

    private final ChartOfAccountsRepository coas;
    private final CoaSegmentRepository segments;
    private final SegmentValueRepository values;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final LedgerPeriodStatusRepository statuses;
    private final OperatingUnitRepository ous;
    private final JournalCategoryRepository categories;

    public ChartDemoStep(
            ChartOfAccountsRepository coas,
            CoaSegmentRepository segments,
            SegmentValueRepository values,
            LedgerRepository ledgers,
            AccountingPeriodRepository periods,
            LedgerPeriodStatusRepository statuses,
            OperatingUnitRepository ous,
            JournalCategoryRepository categories
    ) {
        this.coas = coas;
        this.segments = segments;
        this.values = values;
        this.ledgers = ledgers;
        this.periods = periods;
        this.statuses = statuses;
        this.ous = ous;
        this.categories = categories;
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    @Transactional
    public void run(DemoContext c) {
        ChartOfAccounts coa = new ChartOfAccounts();
        coa.setCode("ANT-COA");
        coa.setName("ANT Standard Chart of Accounts");
        coa.setDelimiter(".");
        coa = coas.save(coa);

        record SegDef(String code, String name, SegmentQualifier q, int len) {}
        List<SegDef> defs = List.of(
                new SegDef("COMPANY", "Company", SegmentQualifier.Balancing, 2),
                new SegDef("COSTCENTRE", "Cost Centre", SegmentQualifier.CostCenter, 3),
                new SegDef("ACCOUNT", "Account", SegmentQualifier.NaturalAccount, 5),
                new SegDef("SUBACCOUNT", "Sub-Account", SegmentQualifier.None, 3),
                new SegDef("PROJECT", "Project", SegmentQualifier.Project, 4),
                new SegDef("INTERCOMPANY", "Intercompany", SegmentQualifier.Intercompany, 2)
        );
        List<CoaSegment> segs = new ArrayList<>();
        for (int i = 0; i < defs.size(); i++) {
            SegDef d = defs.get(i);
            CoaSegment s = new CoaSegment();
            s.setCoaId(coa.getId());
            s.setSegmentNum(i + 1);
            s.setCode(d.code());
            s.setName(d.name());
            s.setQualifier(d.q());
            s.setMaxLength(d.len());
            segs.add(segments.save(s));
        }

        saveVal(segs.get(0).getId(), "01", "Al Noor Trading Co.", null, null, false);
        for (String[] cc : new String[][]{
                {"000", "No Cost Centre"}, {"100", "Head Office"}, {"120", "Procurement"},
                {"130", "Sales - Riyadh"}, {"140", "Warehouse"}, {"200", "Jeddah Branch"}, {"300", "Dammam Yard"}
        }) {
            saveVal(segs.get(1).getId(), cc[0], cc[1], null, null, false);
        }
        saveVal(segs.get(3).getId(), "000", "No Sub-Account", null, null, false);
        saveVal(segs.get(4).getId(), "0000", "No Project", null, null, false);
        saveVal(segs.get(5).getId(), "00", "No Intercompany", null, null, false);

        for (AcctGroup grp : TREE) {
            SegmentValue parent = saveVal(segs.get(2).getId(), grp.val(), grp.desc(), null, grp.type(), true);
            for (AcctLeaf leaf : grp.kids()) {
                saveVal(segs.get(2).getId(), leaf.val(), leaf.desc(), parent.getId(), grp.type(), false);
            }
        }
        c.coaId = coa.getId();

        Ledger ledger = new Ledger();
        ledger.setName("ANT Primary");
        ledger.setLegalEntityId(c.legalEntityId);
        ledger.setCurrency("SAR");
        ledger.setCalendarId(c.calendarId);
        ledger.setCoaId(coa.getId());
        ledger = ledgers.save(ledger);
        c.ledgerId = ledger.getId();

        for (AccountingPeriod p : periods.findByCalendar(c.calendarId, 2026)) {
            if (p.isAdjustment()) continue;
            c.periodByMonth.put(p.getPeriodNum(), p.getId());
            LedgerPeriodStatus st = new LedgerPeriodStatus();
            st.setLedgerId(ledger.getId());
            st.setPeriodId(p.getId());
            st.setStatus(p.getPeriodNum() <= 10 ? PeriodStatus.Open : PeriodStatus.FutureEntry);
            statuses.save(st);
        }

        OperatingUnit ruh = new OperatingUnit();
        ruh.setCode("ANT-RUH");
        ruh.setName("Al Noor Riyadh");
        ruh.setLegalEntityId(c.legalEntityId);
        ruh.setLedgerId(ledger.getId());
        ruh = ous.save(ruh);

        OperatingUnit jed = new OperatingUnit();
        jed.setCode("ANT-JED");
        jed.setName("Al Noor Jeddah");
        jed.setLegalEntityId(c.legalEntityId);
        jed.setLedgerId(ledger.getId());
        jed = ous.save(jed);

        Set<String> haveCats = new HashSet<>();
        categories.findAllByOrderByCodeAsc().forEach(jc -> haveCats.add(jc.getCode()));
        for (String[] cat : new String[][]{
                {"SALES", "Sales"}, {"PURCHASES", "Purchases"}, {"PAYROLL", "Payroll"},
                {"RENT", "Rent"}, {"UTILITIES", "Utilities"}, {"DEPRECIATION", "Depreciation"},
                {"BANKING", "Banking"}, {"ACCRUAL", "Accruals"}, {"ADJUSTMENT", "Adjustments"},
                {"OPENING", "Opening balances"}, {"PROJECTS", "Capital projects"}
        }) {
            if (!haveCats.contains(cat[0])) {
                JournalCategory jc = new JournalCategory();
                jc.setCode(cat[0]);
                jc.setName(cat[1]);
                categories.save(jc);
            }
        }

        c.operatingUnits.put("ANT-RUH", ruh.getId());
        c.operatingUnits.put("ANT-JED", jed.getId());
    }

    private SegmentValue saveVal(long segId, String val, String desc, Long parentId, AccountType type, boolean summary) {
        SegmentValue sv = new SegmentValue();
        sv.setSegmentId(segId);
        sv.setValue(val);
        sv.setDescription(desc);
        sv.setParentId(parentId);
        sv.setAccountType(type);
        sv.setSummary(summary);
        return values.save(sv);
    }
}
