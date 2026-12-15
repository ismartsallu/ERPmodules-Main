package com.erp.api.modules.ar;

import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.modules.inv.Item;
import com.erp.api.modules.inv.ItemRepository;
import com.erp.api.modules.inv.Uom;
import com.erp.api.modules.inv.UomRepository;
import com.erp.api.modules.po.PaymentTerm;
import com.erp.api.modules.po.PaymentTermRepository;
import com.erp.api.modules.po.SupplierService;
import com.erp.api.modules.zatca.ZatcaInvoiceKind;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Component
public class ArCustomersDemoStep implements DemoStep {
    private record CustSpec(
            String name, String nameAr, CustomerType type, String cls,
            String cr, String vat, String nid, String termCode,
            BigDecimal creditLimit, ZatcaInvoiceKind kind, String ouCode,
            String city, String address, String district, String building, String postal,
            String contactName, String email, String phone
    ) {}

    private final SupplierService supplierSvc;
    private final PaymentTermRepository terms;
    private final ArSetupRepository setups;
    private final ArPeriodRepository arPeriods;
    private final DunningLevelRepository dunningLevels;
    private final DisputeService disputeSvc;
    private final CustomerService customerSvc;
    private final ArTransactionService txnSvc;
    private final ItemRepository items;
    private final UomRepository uoms;

    public ArCustomersDemoStep(
            SupplierService supplierSvc, PaymentTermRepository terms,
            ArSetupRepository setups, ArPeriodRepository arPeriods,
            DunningLevelRepository dunningLevels, DisputeService disputeSvc,
            CustomerService customerSvc, ArTransactionService txnSvc,
            ItemRepository items, UomRepository uoms
    ) {
        this.supplierSvc = supplierSvc;
        this.terms = terms;
        this.setups = setups;
        this.arPeriods = arPeriods;
        this.dunningLevels = dunningLevels;
        this.disputeSvc = disputeSvc;
        this.customerSvc = customerSvc;
        this.txnSvc = txnSvc;
        this.items = items;
        this.uoms = uoms;
    }

    @Override
    public int order() {
        return 230;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        supplierSvc.seedStandardPaymentTerms();
        disputeSvc.ensureLookup();

        for (int m = 1; m <= 10; m++) {
            long pid = c.periodByMonth.get(m);
            if (!arPeriods.existsById(new ArPeriodId(c.ledgerId, pid))) {
                ArPeriod ap = new ArPeriod();
                ap.setLedgerId(c.ledgerId);
                ap.setPeriodId(pid);
                ap.setStatus(ArPeriodStatus.Open);
                arPeriods.save(ap);
            }
        }

        Map<String, PaymentTerm> termByCode = new HashMap<>();
        terms.findAllByOrderByCodeAsc().forEach(t -> termByCode.put(t.getCode(), t));
        Long net30Id = termByCode.containsKey("NET30") ? termByCode.get("NET30").getId() : null;

        long rec = c.acc("12010"), rev = c.acc("41010"), frt = c.acc("41020"),
                unapp = c.acc("21020"), wo = c.acc("52110"),
                fxGain = c.acc("41030"), fxLoss = c.acc("52100");
        for (long ouId : c.operatingUnits.values()) {
            if (setups.findByOperatingUnitId(ouId).isEmpty()) {
                ArSetup s = new ArSetup();
                s.setOperatingUnitId(ouId);
                s.setReceivableAccountId(rec);
                s.setRevenueAccountId(rev);
                s.setFreightRevenueAccountId(frt);
                s.setUnappliedAccountId(unapp);
                s.setWriteOffAccountId(wo);
                s.setExchangeGainAccountId(fxGain);
                s.setExchangeLossAccountId(fxLoss);
                s.setDefaultPaymentTermId(net30Id);
                s.setWriteOffApprovalLimit(new BigDecimal("500.00"));
                s.setSmallBalanceLimit(new BigDecimal("25.00"));
                s.setCreditCheckEnabled(true);
                setups.save(s);
            }
        }

        seedDunningLevels();

        long ruh = c.operatingUnits.get("ANT-RUH");
        long jed = c.operatingUnits.get("ANT-JED");

        List<CustSpec> specs = List.of(
                new CustSpec("Riyadh Mega Mart", "أسواق الرياض الكبرى", CustomerType.Organization, "RETAIL",
                        "1010210345", "300210345600003", null, "NET30", new BigDecimal("500000"),
                        ZatcaInvoiceKind.Standard, "ANT-RUH", "Riyadh", "King Abdullah Road", "Al Mughrizat",
                        "4120", "12482", "Bandar Al-Saeed", "ap@riyadhmegamart.demo.local", "+966501112233"),
                new CustSpec("Jeddah Retail Group", "مجموعة جدة للتجزئة", CustomerType.Organization, "RETAIL",
                        "4030455667", "300455667700003", null, "NET30", new BigDecimal("350000"),
                        ZatcaInvoiceKind.Standard, "ANT-JED", "Jeddah", "Tahlia Street", "Al Andalus",
                        "3210", "23326", "Majed Bakhashwain", "finance@jeddahretail.demo.local", "+966552223344"),
                new CustSpec("Eastern Contracting Co.", "شركة الشرق للمقاولات", CustomerType.Organization, "CONTRACTING",
                        "2050887766", "300887766500003", null, "NET60", new BigDecimal("600000"),
                        ZatcaInvoiceKind.Standard, "ANT-RUH", "Dammam", "King Saud Street", "Al Shati",
                        "7412", "32413", "Tariq Al-Qahtani", "accounts@easterncontracting.demo.local", "+966543334455"),
                new CustSpec("Najd Building Supplies", "مؤسسة نجد لمواد البناء", CustomerType.Organization, "WHOLESALE",
                        "1010112233", "300112233400003", null, "NET30", new BigDecimal("250000"),
                        ZatcaInvoiceKind.Standard, "ANT-RUH", "Riyadh", "Al Kharj Road", "Al Sinaiyah",
                        "2815", "14331", "Salman Al-Subaie", "billing@najdbuilding.demo.local", "+966564445566"),
                new CustSpec("Al Faisaliah Hospitality", "الفيصلية للضيافة", CustomerType.Organization, "HOSPITALITY",
                        "1010998877", "300998877600003", null, "NET15", new BigDecimal("200000"),
                        ZatcaInvoiceKind.Standard, "ANT-RUH", "Riyadh", "Olaya Street", "Al Olaya",
                        "6105", "12212", "Lama Al-Zahrani", "invoices@faisaliahhosp.demo.local", "+966535556677"),
                new CustSpec("Ahmed Al-Mansoor", "أحمد المنصور", CustomerType.Individual, "B2C",
                        null, null, "1045678912", "NET15", new BigDecimal("50000"),
                        ZatcaInvoiceKind.Simplified, "ANT-RUH", "Riyadh", "Prince Turki Road", "Hittin",
                        "1190", "13512", "Ahmed Al-Mansoor", "ahmed.mansoor@demo.local", "+966596667788")
        );

        Map<String, Customer> custByName = new LinkedHashMap<>();
        for (CustSpec sp : specs) {
            Long tid = termByCode.containsKey(sp.termCode()) ? termByCode.get(sp.termCode()).getId() : net30Id;
            Customer cust = customerSvc.create(new CustomerService.CustomerInput(
                    sp.name(), sp.nameAr(), sp.type(), sp.cls(), sp.cr(), sp.vat(), sp.nid(),
                    "SA", "SAR", tid, sp.creditLimit(), false, null, true, "VAT15", null, sp.kind()
            ));
            long primaryOu = c.operatingUnits.get(sp.ouCode());
            CustomerSite mainSite = customerSvc.saveSite(cust.getId(), new CustomerService.CustomerSiteInput(
                    "MAIN", sp.city() + " Main", primaryOu, sp.address(), null, sp.building(), "9001",
                    sp.district(), sp.city(), sp.city(), sp.postal(), "SA", true, true, true
            ), null);
            if (primaryOu == jed) {
                customerSvc.saveSite(cust.getId(), new CustomerService.CustomerSiteInput(
                        "RUH", "Riyadh Warehouse Site", ruh, "Exit 18 Industrial", null, "5501", "9002",
                        "Al Sulay", "Riyadh", "Riyadh", "14273", "SA", true, true, false
                ), null);
            }
            customerSvc.saveContact(cust.getId(), new CustomerService.CustomerContactInput(
                    mainSite.getId(), sp.contactName(), "Accounts Payable", sp.email(), sp.phone(), true
            ), null);
            custByName.put(sp.name(), cust);
        }

        Map<String, Item> itemByCode = new HashMap<>();
        items.findAll().forEach(it -> itemByCode.put(it.getCode(), it));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        Item hlm = itemByCode.get("PPE-HLM-WHT");
        Item brg = itemByCode.get("SPM-BRG-6205");
        Item led = itemByCode.get("SPE-LED-50W");
        Item ppr = itemByCode.get("OFC-PPR-A4");

        // Complete historical AR invoices spanning Jul-Oct 2026 (including overdue items for dunning & aging)
        ArTransaction rmmInv1 = completeItemInv(ruh, custByName.get("Riyadh Mega Mart"), c.d(7, 10), "PO-RMM-701",
                "Q3 safety helmet & PPE bulk delivery", hlm, bd(300), bd(28), uomCodes, rev);
        completeItemInv(ruh, custByName.get("Riyadh Mega Mart"), c.d(9, 14), "PO-RMM-904",
                "Facility LED lighting replenishment", led, bd(120), bd(78), uomCodes, rev);
        completeItemInv(jed, custByName.get("Jeddah Retail Group"), c.d(8, 5), "PO-JRG-812",
                "Jeddah branch office supplies", ppr, bd(400), bd(21), uomCodes, rev);
        completeItemInv(ruh, custByName.get("Eastern Contracting Co."), c.d(7, 22), "PO-ECC-730",
                "Mechanical bearings batch - Jubail site", brg, bd(250), bd(36), uomCodes, rev);
        completeItemInv(ruh, custByName.get("Najd Building Supplies"), c.d(8, 18), "PO-NBS-819",
                "Safety helmets & industrial lighting", led, bd(90), bd(80), uomCodes, rev);
        ArTransaction fhInv = completeItemInv(ruh, custByName.get("Al Faisaliah Hospitality"), c.d(9, 25), "PO-AFH-925",
                "Annual preventative maintenance supplies", hlm, bd(150), bd(30), uomCodes, rev);

        // Simplified B2C cash-style invoice
        completeItemInv(ruh, custByName.get("Ahmed Al-Mansoor"), c.d(10, 5), null,
                "Retail walk-in safety gear purchase", hlm, bd(12), bd(32), uomCodes, rev);

        // Open EUR invoice from August (rate 4.13 -> Oct rate 4.12 produces real unrealised FX loss in ArExtrasDemoStep)
        txnSvc.createAndComplete(new ArTransactionService.ArTransactionInput(
                ArTransactionClass.Invoice, ruh, custByName.get("Eastern Contracting Co.").getId(),
                null, null, c.d(8, 15), c.d(8, 15), c.d(8, 15),
                "EUR", null, null, ZatcaInvoiceKind.Standard, null, null, "PO-ECC-EUR-815",
                "Export project engineering support (EUR)",
                List.of(new ArTransactionService.ArTransactionLineInput(
                        ArLineType.Misc, null, "Field engineering supervision package", bd(1), "LS",
                        new BigDecimal("12000.00"), "VAT0", frt, BigDecimal.ZERO, null
                )),
                "MANUAL", null
        ), false);

        // Credit memo referencing July Riyadh Mega Mart invoice (partial return credit)
        ArTransaction cm = txnSvc.createCreditMemo(rmmInv1.getId(), new ArTransactionService.CreditMemoRequest(
                "Volume rebate adjustment on July helmet shipment", c.d(8, 2),
                List.of(new ArTransactionService.CreditMemoLineRequest(1, bd(25)))
        ));
        txnSvc.complete(cm.getId());

        // Second invoice on Najd Building Supplies in Oct for payment plan & collection coverage
        if (fhInv.getId() > 0) {
            completeItemInv(ruh, custByName.get("Najd Building Supplies"), c.d(9, 5), "PO-NBS-905",
                    "Bearing spares order #2", brg, bd(180), bd(38), uomCodes, rev);
        }
    }

    private ArTransaction completeItemInv(
            long ouId, Customer cust, LocalDate date, String po, String desc,
            Item item, BigDecimal qty, BigDecimal price, Map<Long, String> uomCodes, long revAcct
    ) {
        String uomCode = uomCodes.getOrDefault(item.getPrimaryUomId(), "EA");
        return txnSvc.createAndComplete(new ArTransactionService.ArTransactionInput(
                ArTransactionClass.Invoice, ouId, cust.getId(), null, null,
                date, date, date, cust.getCurrency(), null, cust.getPaymentTermId(),
                cust.getInvoiceKind(), null, null, po, desc,
                List.of(new ArTransactionService.ArTransactionLineInput(
                        ArLineType.Item, item.getId(), item.getDescription(), qty, uomCode,
                        price, "VAT15", revAcct, BigDecimal.ZERO, null
                )),
                "MANUAL", null
        ), false);
    }

    private void seedDunningLevels() {
        if (!dunningLevels.findAll().isEmpty()) return;
        record Lvl(int seq, String code, String name, int days, String subj, String body) {}
        List<Lvl> defs = List.of(
                new Lvl(10, "REM1", "First Friendly Reminder (15+ days)", 15,
                        "Payment reminder - overdue invoices", "Dear {{customer}},\n\nKindly arrange settlement for your overdue invoices listed below totaling {{total}} {{currency}}."),
                new Lvl(20, "REM2", "Second Notice (30+ days)", 30,
                        "Second overdue notice - action required", "Dear {{customer}},\n\nThe following invoices remain unpaid for more than 30 days ({{total}} {{currency}}). Please remit payment promptly."),
                new Lvl(30, "REM3", "Escalation Notice (60+ days)", 60,
                        "Escalated overdue statement (60+ days)", "Dear {{customer}},\n\nYour account has invoices over 60 days past due totaling {{total}} {{currency}}. Credit hold may apply."),
                new Lvl(40, "FINAL", "Final Legal Demand (90+ days)", 90,
                        "Final demand prior to collection action", "Dear {{customer}},\n\nDespite prior reminders, {{total}} {{currency}} remains past due. Please settle immediately.")
        );
        for (Lvl l : defs) {
            DunningLevel dl = new DunningLevel();
            dl.setSequence(l.seq());
            dl.setCode(l.code());
            dl.setName(l.name());
            dl.setDaysOverdue(l.days());
            dl.setSubject(l.subj());
            dl.setBody(l.body());
            dl.setActive(true);
            dunningLevels.save(dl);
        }
    }

    private static BigDecimal bd(double v) { return BigDecimal.valueOf(v); }
}
