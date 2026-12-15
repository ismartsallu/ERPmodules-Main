package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.po.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Component
public class PurchaseOrderDemoStep implements DemoStep {
    private record L(String item, String desc, BigDecimal qty, BigDecimal price, String acc) {
        L(String item, String desc, double qty, double price) {
            this(item, desc, BigDecimal.valueOf(qty), BigDecimal.valueOf(price), null);
        }
        L(String item, String desc, double qty, double price, String acc) {
            this(item, desc, BigDecimal.valueOf(qty), BigDecimal.valueOf(price), acc);
        }
    }

    private final PoService svc;
    private final PurchaseOrderRepository posRepo;
    private final PoLineRepository linesRepo;
    private final SupplierRepository suppliersRepo;
    private final SupplierSiteRepository sitesRepo;
    private final ItemRepository itemsRepo;
    private final InventoryOrgRepository orgsRepo;
    private final UomRepository uomsRepo;

    public PurchaseOrderDemoStep(
            PoService svc, PurchaseOrderRepository posRepo, PoLineRepository linesRepo,
            SupplierRepository suppliersRepo, SupplierSiteRepository sitesRepo,
            ItemRepository itemsRepo, InventoryOrgRepository orgsRepo, UomRepository uomsRepo
    ) {
        this.svc = svc;
        this.posRepo = posRepo;
        this.linesRepo = linesRepo;
        this.suppliersRepo = suppliersRepo;
        this.sitesRepo = sitesRepo;
        this.itemsRepo = itemsRepo;
        this.orgsRepo = orgsRepo;
        this.uomsRepo = uomsRepo;
    }

    @Override
    public int order() {
        return 140;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        Map<String, Supplier> sups = new HashMap<>();
        suppliersRepo.findAll().forEach(s -> sups.put(s.getName(), s));
        List<SupplierSite> allSites = sitesRepo.findAll();
        Map<String, Long> items = new HashMap<>();
        itemsRepo.findAll().forEach(i -> items.put(i.getCode(), i.getId()));
        Map<String, InventoryOrg> orgs = new HashMap<>();
        orgsRepo.findAll().forEach(o -> orgs.put(o.getCode(), o));
        long hrUom = uomsRepo.findByCode("HR").orElseThrow().getId();
        long expense = c.acc("100.52040");
        long buyer = c.users.get("buyer@demo.local");
        long buyer2 = c.users.get("buyer2@demo.local");

        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Al Noor Safety Equipment Co.", "ANT-RUH", "RWH", c.d(6, 3),
                List.of(new L("PPE-HLM-WHT", null, 200, 18.5), new L("PPE-GOG", null, 150, 12)), true, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Riyadh Electrical Supplies Co.", "ANT-RUH", "RWH", c.d(6, 17),
                List.of(new L("SPE-MCB-32A", null, 60, 42), new L("SPE-CONT-25A", null, 30, 65)), true, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Saudi Office Pro Trading", "ANT-RUH", "RWH", c.d(7, 2),
                List.of(new L("OFC-PPR-A4", null, 600, 11.5), new L("OFC-TNR-85A", null, 20, 285)), true, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Najd Mechanical Maintenance Co.", "ANT-RUH", "RWH", c.d(7, 14),
                List.of(new L("SPM-BRG-6205", null, 300, 14.2), new L("SPM-BELT-B52", null, 80, 36)), true, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Jeddah Industrial Bearings Est.", "ANT-JED", "JWH", c.d(7, 21),
                List.of(new L("SPM-BRG-6308", null, 150, 26), new L("SPM-PUMP-2HP", null, 4, 1850)), true, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Al Madar Cable and Wire Co.", "ANT-RUH", "RWH", c.d(8, 5),
                List.of(new L("SPE-CBL-4MM", null, 2500, 6.8)), true, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Al Faisal Calibration Services", "ANT-RUH", "RWH", c.d(8, 11),
                List.of(new L(null, "Annual calibration of lab instruments", 40, 350, "100.52040")), true, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Hijaz Fasteners and Tools Trading", "ANT-JED", "JWH", c.d(8, 26),
                List.of(new L("SPM-GRS-EP2", null, 24, 310)), true, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Tabuk Water and Beverages Co.", "ANT-JED", "JWH", c.d(9, 8),
                List.of(new L("OFC-WATER-330", null, 200, 24), new L("OFC-SANT-500", null, 120, 9.5)), true, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Istanbul Ambalaj Sanayi A.S.", "ANT-RUH", "RWH", c.d(9, 15),
                List.of(new L("OFC-PEN-BLU", null, 300, 8.2)), true, "USD");

        // Amended PO
        PurchaseOrder amended = make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2,
                "Al Noor Safety Equipment Co.", "ANT-RUH", "RWH", c.d(9, 22),
                List.of(new L("PPE-GLV-NIT", null, 100, 38), new L("PPE-HLM-YLW", null, 120, 19)), true, null);
        List<PoLine> origLines = linesRepo.findByPoIdOrderByLineNumberAsc(amended.getId());
        List<PoService.PoLineInput> revInputs = new ArrayList<>();
        for (PoLine l : origLines) {
            revInputs.add(new PoService.PoLineInput(
                    l.getId(), l.getItemId(), null, l.getDescription(), l.getUomId(),
                    l.getLineNumber() == 1 ? BigDecimal.valueOf(140) : l.getQuantity(),
                    l.getLineNumber() == 1 ? new BigDecimal("36.5") : l.getUnitPrice(),
                    l.getTaxCode(), l.getNeedByDate(), null, null, null, null,
                    orgs.get("RWH").getId(), null, null, null, null
            ));
        }
        svc.update(amended.getId(), new PoService.PurchaseOrderInput(
                amended.getOperatingUnitId(), PoType.Standard, amended.getSupplierId(), amended.getSupplierSiteId(),
                null, null, null, amended.getPaymentTermId(), amended.getDescription(), null, null, null, null,
                "Quantity increased and glove price renegotiated", revInputs
        ), c.d(10, 3));
        svc.approveDemo(amended.getId(), c.d(10, 3));

        // Drafts
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Riyadh Electrical Supplies Co.", "ANT-RUH", "RWH", c.d(10, 20),
                List.of(new L("SPE-LED-50W", null, 80, 55)), false, null);
        make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Hijaz Fasteners and Tools Trading", "ANT-JED", "JWH", c.d(10, 22),
                List.of(new L("SPM-BELT-B52", null, 60, 36)), false, null);

        // Waiting for approval
        PurchaseOrder p1 = make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Najd Mechanical Maintenance Co.", "ANT-RUH", "RWH", c.d(10, 24),
                List.of(new L("SPE-MTR-5KW", null, 6, 1450)), false, null);
        c.actAs(buyer);
        svc.submit(p1.getId(), false, null, c.d(10, 24));
        c.actAs(c.adminUserId);

        PurchaseOrder p2 = make(c, sups, allSites, items, orgs, hrUom, expense, buyer, buyer2, "Al Noor Safety Equipment Co.", "ANT-RUH", "RWH", c.d(10, 27),
                List.of(new L("PPE-HLM-WHT", null, 300, 18.5), new L("PPE-GOG", null, 100, 12)), false, null);
        c.actAs(buyer);
        svc.submit(p2.getId(), false, null, c.d(10, 27));
        c.actAs(c.adminUserId);
    }

    private PurchaseOrder make(
            DemoContext c, Map<String, Supplier> sups, List<SupplierSite> sites,
            Map<String, Long> items, Map<String, InventoryOrg> orgs, long hrUom, long expense,
            long buyer, long buyer2, String supplier, String ouCode, String orgCode,
            LocalDate date, List<L> lines, boolean approve, String currency
    ) {
        Supplier s = sups.get(supplier);
        long ouId = c.operatingUnits.get(ouCode);
        SupplierSite site = sites.stream()
                .filter(x -> x.getSupplierId() == s.getId() && x.getOperatingUnitId() == ouId)
                .findFirst().orElseThrow();
        List<PoService.PoLineInput> inputs = new ArrayList<>();
        for (L l : lines) {
            inputs.add(new PoService.PoLineInput(
                    null,
                    l.item() == null ? null : items.get(l.item()),
                    null,
                    l.desc(),
                    l.item() == null ? hrUom : null,
                    l.qty(),
                    l.price(),
                    null,
                    date.plusDays(14),
                    null, null, null, null,
                    orgs.get(orgCode).getId(),
                    null,
                    l.acc() == null ? null : expense,
                    null, null
            ));
        }
        Map<String, Object> created = svc.create(new PoService.PurchaseOrderInput(
                ouId, PoType.Standard, s.getId(), site.getId(), currency,
                null, null, null, "Demo purchase order", null, null, null, null, null, inputs
        ), date);
        long poId = ((Number) created.get("id")).longValue();
        PurchaseOrder po = posRepo.findById(poId).orElseThrow();
        po.setBuyerUserId("ANT-JED".equals(ouCode) ? buyer2 : buyer);
        posRepo.save(po);
        if (approve) svc.approveDemo(po.getId(), date);
        return posRepo.findById(poId).orElseThrow();
    }
}
