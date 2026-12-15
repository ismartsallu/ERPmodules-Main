package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Component
public class InventoryTxnDemoStep implements DemoStep {
    private record CostRule(String prefix, BigDecimal cost) {}

    private static final List<CostRule> COSTS = List.of(
            new CostRule("PPE-HLM", bd(18)), new CostRule("PPE-BOOT", bd(95)), new CostRule("PPE-SUIT", bd(140)),
            new CostRule("PPE-GLV", bd(35)), new CostRule("PPE-GOG", bd(12)), new CostRule("SPM-BRG-6205", bd(22)),
            new CostRule("SPM-BRG-6308", bd(48)), new CostRule("SPM-BELT", bd(30)), new CostRule("SPM-PUMP", bd(850)),
            new CostRule("SPM-GRS", bd(210)), new CostRule("SPE-MTR", bd(1450)), new CostRule("SPE-CBL", new BigDecimal("6.5")),
            new CostRule("SPE-MCB", bd(38)), new CostRule("SPE-LED", bd(55)), new CostRule("SPE-CONT", bd(65)),
            new CostRule("OFC-PPR", bd(14)), new CostRule("OFC-TNR", bd(120)), new CostRule("OFC-PEN", bd(22)),
            new CostRule("OFC-SANT", bd(9)), new CostRule("OFC-WATER", bd(11))
    );

    private static BigDecimal bd(double v) { return BigDecimal.valueOf(v); }

    private static BigDecimal costOf(String code) {
        return COSTS.stream()
                .filter(r -> code.startsWith(r.prefix()))
                .max(Comparator.comparingInt(r -> r.prefix().length()))
                .map(CostRule::cost)
                .orElse(bd(25));
    }

    private final InventoryEngine engine;
    private final InventoryOrgRepository orgRepo;
    private final InvPeriodRepository periodRepo;
    private final SubInventoryRepository subRepo;
    private final LocatorRepository locatorRepo;
    private final ItemRepository itemRepo;
    private final ItemOrgRepository itemOrgRepo;

    public InventoryTxnDemoStep(
            InventoryEngine engine, InventoryOrgRepository orgRepo,
            InvPeriodRepository periodRepo, SubInventoryRepository subRepo,
            LocatorRepository locatorRepo, ItemRepository itemRepo,
            ItemOrgRepository itemOrgRepo
    ) {
        this.engine = engine;
        this.orgRepo = orgRepo;
        this.periodRepo = periodRepo;
        this.subRepo = subRepo;
        this.locatorRepo = locatorRepo;
        this.itemRepo = itemRepo;
        this.itemOrgRepo = itemOrgRepo;
    }

    @Override
    public int order() {
        return 110;
    }

    @Override
    public void run(DemoContext c) {
        List<String> codes = List.of("RWH", "JWH", "DMY");
        Map<String, InventoryOrg> orgs = new LinkedHashMap<>();
        for (String code : codes) {
            orgRepo.findByCode(code).ifPresent(o -> orgs.put(code, o));
        }
        InventoryOrg rwh = orgs.get("RWH");
        rwh.setCostGroup("RWH");
        orgRepo.save(rwh);

        for (InventoryOrg o : orgs.values()) {
            for (int m = 1; m <= 10; m++) {
                InvPeriod p = new InvPeriod();
                p.setOrgId(o.getId());
                p.setPeriodId(c.periodByMonth.get(m));
                p.setStatus(InvPeriodStatus.Open);
                periodRepo.save(p);
            }
        }

        Map<String, SubInventory> subMap = new HashMap<>();
        Map<String, List<Long>> locs = new HashMap<>();
        for (String code : codes) {
            long oid = orgs.get(code).getId();
            for (SubInventory s : subRepo.findByOrgId(oid)) {
                subMap.put(code + ":" + s.getCode(), s);
            }
            long mainId = subMap.get(code + ":MAIN").getId();
            locs.put(code, locatorRepo.findBySubInventoryIdOrderByCodeAsc(mainId).stream().map(Locator::getId).toList());
        }

        long cogs = c.acc("51010");
        long grni = c.acc("21020");

        Map<Long, Item> itemById = new HashMap<>();
        Map<String, Long> idByCode = new HashMap<>();
        for (Item it : itemRepo.findAll()) {
            itemById.put(it.getId(), it);
            idByCode.put(it.getCode(), it.getId());
        }

        List<ItemOrg> stocked = itemOrgRepo.findByOrgIdInAndIsActiveTrue(List.of(rwh.getId(), orgs.get("JWH").getId())).stream()
                .filter(io -> {
                    Item it = itemById.get(io.getItemId());
                    return it != null && it.getItemType() == ItemType.Inventory;
                })
                .sorted(Comparator.comparing(io -> itemById.get(io.getItemId()).getCode()))
                .toList();

        Map<String, Long> where = new HashMap<>();
        int n = 0;
        for (ItemOrg io : stocked) {
            Item it = itemById.get(io.getItemId());
            String orgCode = io.getOrgId() == rwh.getId() ? "RWH" : "JWH";
            BigDecimal maxQ = io.getMaxQty() != null ? io.getMaxQty() : bd(20);
            BigDecimal mult = "RWH".equals(orgCode) ? new BigDecimal("0.5") : new BigDecimal("0.25");
            BigDecimal qty = maxQ.multiply(mult).setScale(0, RoundingMode.HALF_UP).max(bd(2));
            List<Long> orgLocs = locs.get(orgCode);
            long loc = orgLocs.get(n++ % orgLocs.size());
            where.put(orgCode + ":" + it.getId(), loc);
            BigDecimal cost = costOf(it.getCode()).multiply("JWH".equals(orgCode) ? new BigDecimal("1.04") : BigDecimal.ONE).setScale(2, RoundingMode.HALF_UP);

            List<InventoryEngine.TxnLotInput> lots = null;
            List<String> serials = null;
            if (io.isLotControlled()) {
                BigDecimal a = qty.divideToIntegralValue(bd(2));
                LocalDate exp = "OFC-SANT-500".equals(it.getCode()) ? c.d(9, 15) : null;
                lots = List.of(
                        new InventoryEngine.TxnLotInput("L" + orgCode + "-" + it.getCode() + "-01", exp, a),
                        new InventoryEngine.TxnLotInput("L" + orgCode + "-" + it.getCode() + "-02", null, qty.subtract(a))
                );
            }
            if (io.getSerialControl() == SerialControl.AtReceipt) {
                serials = new ArrayList<>();
                for (int k = 1; k <= qty.intValue(); k++) {
                    serials.add(String.format("%s-%s-%03d", it.getCode(), orgCode, k));
                }
            }
            run(orgs, subMap, "MISC_RECEIPT", c.d(1, 5), orgCode, it.getId(), qty, "MAIN", loc,
                    lots, serials, null, null, null, cost, grni, null, "Opening stock FY2026");
        }

        long hlm = idByCode.get("PPE-HLM-WHT");
        long cbl = idByCode.get("SPE-CBL-4MM");
        long brg = idByCode.get("SPM-BRG-6205");
        long belt = idByCode.get("SPM-BELT-B52");
        long sant = idByCode.get("OFC-SANT-500");
        long gog = idByCode.get("PPE-GOG");
        long mtr = idByCode.get("SPE-MTR-5KW");
        long ppr = idByCode.get("OFC-PPR-A4");
        long b6308 = idByCode.get("SPM-BRG-6308");

        run(orgs, subMap, "MISC_ISSUE", c.d(6, 10), "RWH", hlm, bd(20), "MAIN", where.get("RWH:" + hlm), null, null, null, null, null, null, cogs, null, "Site safety campaign");
        run(orgs, subMap, "MISC_ISSUE", c.d(6, 12), "RWH", cbl, bd(300), "MAIN", where.get("RWH:" + cbl), null, null, null, null, null, null, cogs, null, "Workshop wiring job");
        run(orgs, subMap, "SUBINV_TRANSFER", c.d(6, 15), "RWH", brg, bd(20), "MAIN", where.get("RWH:" + brg), null, null, null, "QC", null, null, null, null, "Sent for quality check");
        run(orgs, subMap, "MISC_RECEIPT", c.d(6, 20), "RWH", brg, bd(100), "MAIN", where.get("RWH:" + brg), null, null, null, null, null, bd(24), grni, null, "Supplier top-up");

        String ship = run(orgs, subMap, "INTERORG_SHIP", c.d(7, 8), "RWH", brg, bd(60), "MAIN", where.get("RWH:" + brg), null, null, "JWH", null, null, null, null, null, "Replenish Jeddah")
                .get(0).getShipmentNumber();
        long jwhBrgLoc = where.getOrDefault("JWH:" + brg, locs.get("JWH").get(0));
        run(orgs, subMap, "INTERORG_RECEIPT", c.d(7, 12), "JWH", brg, bd(40), "MAIN", jwhBrgLoc, null, null, null, null, null, null, null, ship, "First truck");
        run(orgs, subMap, "INTERORG_RECEIPT", c.d(8, 4), "JWH", brg, bd(20), "MAIN", jwhBrgLoc, null, null, null, null, null, null, null, ship, "Second truck");

        ItemOrg dmyBelt = new ItemOrg();
        dmyBelt.setItemId(belt);
        dmyBelt.setOrgId(orgs.get("DMY").getId());
        dmyBelt.setDefaultSubInventoryId(subMap.get("DMY:MAIN").getId());
        itemOrgRepo.save(dmyBelt);
        run(orgs, subMap, "DIRECT_ORG_TRANSFER", c.d(8, 3), "RWH", belt, bd(15), "MAIN", where.get("RWH:" + belt), null, null, "DMY", "MAIN", locs.get("DMY").get(0), null, null, null, "Yard maintenance");

        run(orgs, subMap, "MISC_ISSUE", c.d(8, 12), "RWH", sant, bd(10), "MAIN", where.get("RWH:" + sant),
                List.of(new InventoryEngine.TxnLotInput("LRWH-OFC-SANT-500-01", null, bd(10))), null, null, null, null, null, cogs, null, "Office consumption");
        run(orgs, subMap, "MISC_ISSUE", c.d(8, 20), "JWH", gog, bd(10), "MAIN", where.get("JWH:" + gog), null, null, null, null, null, null, cogs, null, null);
        run(orgs, subMap, "SUBINV_TRANSFER", c.d(8, 25), "JWH", gog, bd(5), "MAIN", where.get("JWH:" + gog), null, null, null, "RET", null, null, null, null, "Customer return");

        run(orgs, subMap, "AVG_COST_UPDATE", c.d(9, 1), "RWH", brg, BigDecimal.ZERO, "MAIN", null, null, null, null, null, null, bd(25), null, null, "Supplier price revision");
        run(orgs, subMap, "MISC_ISSUE", c.d(9, 10), "RWH", mtr, bd(1), "MAIN", where.get("RWH:" + mtr), null, List.of("SPE-MTR-5KW-RWH-001"), null, null, null, null, cogs, null, "Pump house refurbishment");
        run(orgs, subMap, "MISC_ISSUE", c.d(9, 18), "JWH", ppr, bd(80), "MAIN", where.get("JWH:" + ppr), null, null, null, null, null, null, cogs, null, null);
        run(orgs, subMap, "MISC_RECEIPT", c.d(10, 6), "JWH", b6308, bd(40), "MAIN", where.get("JWH:" + b6308), null, null, null, null, null, bd(51), grni, null, "Local purchase");
    }

    private List<MaterialTransaction> run(
            Map<String, InventoryOrg> orgs, Map<String, SubInventory> subs,
            String type, LocalDate d, String org, long item, BigDecimal qty, String sub, Long loc,
            List<InventoryEngine.TxnLotInput> lots, List<String> serials,
            String toOrg, String toSub, Long toLoc, BigDecimal cost, Long dist, String shipment, String reference
    ) {
        return engine.process(new InventoryEngine.TxnRequest(
                orgs.get(org).getId(), type, d, item, qty, null, subs.get(org + ":" + sub).getId(), loc,
                lots, serials,
                toOrg == null ? null : orgs.get(toOrg).getId(),
                toSub == null ? null : subs.get((toOrg != null ? toOrg : org) + ":" + toSub).getId(),
                toLoc, cost, dist, null, reference, null, null, null, shipment
        ));
    }
}
