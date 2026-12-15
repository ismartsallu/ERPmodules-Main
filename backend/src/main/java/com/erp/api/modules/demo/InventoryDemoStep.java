package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

@Component
public class InventoryDemoStep implements DemoStep {
    private record OrgSpec(String code, String name, String ou, String location, boolean master) {}
    private record SubSpec(String code, String name, SubInventoryType type, boolean tracked, LocatorControl loc) {}
    private record ItemSpec(String code, String desc, ItemType type, String cat, String uom, String barcode,
                            boolean lot, SerialControl serial, Integer shelf, BigDecimal min, BigDecimal max, List<String> sizes) {}

    private static final List<OrgSpec> ORGS = List.of(
            new OrgSpec("ANM", "ANT Item Master", "ANT-RUH", "RUH-HQ", true),
            new OrgSpec("RWH", "Riyadh Warehouse", "ANT-RUH", "RUH-WH", false),
            new OrgSpec("JWH", "Jeddah Warehouse", "ANT-JED", "JED-BR", false),
            new OrgSpec("DMY", "Dammam Yard", "ANT-RUH", "DMM-YD", false)
    );

    private static final List<SubSpec> SUBS = List.of(
            new SubSpec("MAIN", "Main stores", SubInventoryType.Storage, true, LocatorControl.Prespecified),
            new SubSpec("RECV", "Receiving dock", SubInventoryType.Receiving, true, LocatorControl.None),
            new SubSpec("QC", "Quality inspection", SubInventoryType.Storage, true, LocatorControl.None),
            new SubSpec("RET", "Returns", SubInventoryType.Storage, true, LocatorControl.None),
            new SubSpec("EXP", "Expense store", SubInventoryType.Storage, false, LocatorControl.None)
    );

    private static BigDecimal bd(double v) { return BigDecimal.valueOf(v); }

    private static final List<ItemSpec> ITEMS = List.of(
            new ItemSpec("PPE-HLM-WHT", "Safety helmet, white, EN397", ItemType.Inventory, "PPE.HELMET", "EA", "6281000100017", false, SerialControl.None, null, bd(50), bd(400), null),
            new ItemSpec("PPE-HLM-YLW", "Safety helmet, yellow, EN397", ItemType.Inventory, "PPE.HELMET", "EA", "6281000100024", false, SerialControl.None, null, bd(50), bd(400), null),
            new ItemSpec("PPE-BOOT", "Safety boots, steel toe S3", ItemType.Inventory, "PPE.BOOTS", "EA", null, false, SerialControl.None, null, bd(20), bd(200), List.of("40", "41", "42", "43", "44", "45")),
            new ItemSpec("PPE-SUIT", "Coverall suit, flame retardant", ItemType.Inventory, "PPE.SUIT", "EA", null, false, SerialControl.None, null, bd(20), bd(150), List.of("M", "L", "XL", "XXL")),
            new ItemSpec("PPE-GLV-NIT", "Nitrile gloves, box of 100", ItemType.Inventory, "PPE.SUIT", "BOX10", "6281000100109", true, SerialControl.None, 730, bd(30), bd(300), null),
            new ItemSpec("PPE-GOG", "Safety goggles, anti-fog", ItemType.Inventory, "PPE.HELMET", "EA", "6281000100116", false, SerialControl.None, null, bd(40), bd(250), null),
            new ItemSpec("SPM-BRG-6205", "Ball bearing 6205-2RS", ItemType.Inventory, "SPARES.MECH", "EA", "4005176205001", false, SerialControl.None, null, bd(100), bd(800), null),
            new ItemSpec("SPM-BRG-6308", "Ball bearing 6308-ZZ", ItemType.Inventory, "SPARES.MECH", "EA", "4005176308002", false, SerialControl.None, null, bd(40), bd(300), null),
            new ItemSpec("SPM-BELT-B52", "V-belt B52", ItemType.Inventory, "SPARES.MECH", "EA", null, false, SerialControl.None, null, bd(20), bd(120), null),
            new ItemSpec("SPM-PUMP-2HP", "Centrifugal pump 2 HP", ItemType.Inventory, "SPARES.MECH", "EA", null, false, SerialControl.AtReceipt, null, bd(2), bd(10), null),
            new ItemSpec("SPM-GRS-EP2", "Grease EP2, 15 kg pail", ItemType.Inventory, "SPARES.MECH", "EA", null, true, SerialControl.None, 1095, bd(10), bd(60), null),
            new ItemSpec("SPE-MTR-5KW", "Electric motor 5.5 kW, 3-phase", ItemType.Inventory, "SPARES.ELEC", "EA", null, false, SerialControl.AtReceipt, null, bd(2), bd(12), null),
            new ItemSpec("SPE-CBL-4MM", "Cable 4 mm² copper, per metre", ItemType.Inventory, "SPARES.ELEC", "M", null, false, SerialControl.None, null, bd(500), bd(5000), null),
            new ItemSpec("SPE-MCB-32A", "Circuit breaker 32 A, 3-pole", ItemType.Inventory, "SPARES.ELEC", "EA", "3606480093011", false, SerialControl.None, null, bd(20), bd(150), null),
            new ItemSpec("SPE-LED-50W", "LED flood light 50 W", ItemType.Inventory, "SPARES.ELEC", "EA", "8718699650012", false, SerialControl.None, null, bd(15), bd(100), null),
            new ItemSpec("SPE-CONT-25A", "Contactor 25 A, 230 V coil", ItemType.Inventory, "SPARES.ELEC", "EA", null, false, SerialControl.None, null, bd(10), bd(80), null),
            new ItemSpec("OFC-PPR-A4", "Copy paper A4 80 gsm, ream", ItemType.Inventory, "CONSUMABLE.OFFICE", "EA", "6281000200014", false, SerialControl.None, null, bd(100), bd(1000), null),
            new ItemSpec("OFC-TNR-85A", "Toner cartridge 85A", ItemType.Inventory, "CONSUMABLE.OFFICE", "EA", "0884962772327", false, SerialControl.None, null, bd(10), bd(60), null),
            new ItemSpec("OFC-PEN-BLU", "Ballpoint pen blue, box of 50", ItemType.Inventory, "CONSUMABLE.OFFICE", "EA", null, false, SerialControl.None, null, bd(10), bd(80), null),
            new ItemSpec("OFC-SANT-500", "Hand sanitiser 500 ml", ItemType.Inventory, "CONSUMABLE.OFFICE", "EA", null, true, SerialControl.None, 540, bd(24), bd(240), null),
            new ItemSpec("OFC-WATER-330", "Drinking water 330 ml, carton of 40", ItemType.Inventory, "CONSUMABLE.OFFICE", "EA", "6281012300011", true, SerialControl.None, 365, bd(50), bd(400), null),
            new ItemSpec("FA-LAPTOP-14", "Laptop 14\" business", ItemType.FixedAsset, "CONSUMABLE.OFFICE", "EA", null, false, SerialControl.AtReceipt, null, BigDecimal.ZERO, BigDecimal.ZERO, null),
            new ItemSpec("FA-FORKLIFT-3T", "Forklift 3 t diesel", ItemType.FixedAsset, "SPARES.MECH", "EA", null, false, SerialControl.AtReceipt, null, BigDecimal.ZERO, BigDecimal.ZERO, null),
            new ItemSpec("SRV-MAINT-HVAC", "HVAC maintenance service", ItemType.Service, "SPARES.MECH", "HR", null, false, SerialControl.None, null, BigDecimal.ZERO, BigDecimal.ZERO, null),
            new ItemSpec("SRV-CALIB", "Instrument calibration service", ItemType.Service, "SPARES.ELEC", "HR", null, false, SerialControl.None, null, BigDecimal.ZERO, BigDecimal.ZERO, null)
    );

    private final InvUomController uomCtrl;
    private final InvCategoryController catCtrl;
    private final InvSetupController setupCtrl;
    private final UomClassRepository uomClassRepo;
    private final UomRepository uomRepo;
    private final CategorySetRepository setRepo;
    private final CategoryRepository catRepo;
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final LocatorRepository locatorRepo;
    private final ShippingNetworkRepository networkRepo;
    private final ItemService items;

    public InventoryDemoStep(
            InvUomController uomCtrl, InvCategoryController catCtrl, InvSetupController setupCtrl,
            UomClassRepository uomClassRepo, UomRepository uomRepo,
            CategorySetRepository setRepo, CategoryRepository catRepo,
            InventoryOrgRepository orgRepo, SubInventoryRepository subRepo,
            LocatorRepository locatorRepo, ShippingNetworkRepository networkRepo, ItemService items
    ) {
        this.uomCtrl = uomCtrl;
        this.catCtrl = catCtrl;
        this.setupCtrl = setupCtrl;
        this.uomClassRepo = uomClassRepo;
        this.uomRepo = uomRepo;
        this.setRepo = setRepo;
        this.catRepo = catRepo;
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.locatorRepo = locatorRepo;
        this.networkRepo = networkRepo;
        this.items = items;
    }

    @Override
    public int order() {
        return 100;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        uomCtrl.seedUoms();
        if (uomRepo.findByCode("BOX10").isEmpty()) {
            UomClass qtyClass = uomClassRepo.findByCode("QUANTITY").orElseThrow();
            Uom u = new Uom();
            u.setCode("BOX10");
            u.setName("Box of 10");
            u.setClassId(qtyClass.getId());
            u.setRateToBase(BigDecimal.TEN);
            uomRepo.save(u);
        }

        catCtrl.seedCategorySets();
        catCtrl.seedStatuses();
        setupCtrl.seedTransactionTypes();

        CategorySet invSet = setRepo.findByCode("INV").orElseThrow();
        for (String[] cat : new String[][]{
                {"PPE.HELMET", "Safety helmets"}, {"PPE.BOOTS", "Safety boots"}, {"PPE.SUIT", "Overall suits"},
                {"SPARES.MECH", "Mechanical spares"}, {"SPARES.ELEC", "Electrical spares"}, {"CONSUMABLE.OFFICE", "Office consumables"}
        }) {
            ensureCategory(invSet.getId(), cat[0], cat[1]);
        }
        setRepo.findByCode("PO").ifPresent(poSet -> {
            ensureCategory(poSet.getId(), "PPE", "Personal protective equipment");
            ensureCategory(poSet.getId(), "SPARES", "Spare parts");
            ensureCategory(poSet.getId(), "CONSUMABLE", "Consumables");
        });

        long inv = c.acc("13010"), recv = c.acc("21020"), cogs = c.acc("51010"), adj = c.acc("53010");
        Map<String, InventoryOrg> orgs = new LinkedHashMap<>();
        for (OrgSpec o : ORGS) {
            InventoryOrg e = new InventoryOrg();
            e.setCode(o.code());
            e.setName(o.name());
            e.setLegalEntityId(c.legalEntityId);
            e.setOperatingUnitId(c.operatingUnits.get(o.ou()));
            e.setLedgerId(c.ledgerId);
            e.setLocationId(c.locations.get(o.location()));
            e.setItemMaster(o.master());
            if ("DMY".equals(o.code())) e.setCostGroup("RWH");
            e.setInventoryAccountId(inv);
            e.setReceivingAccountId(recv);
            e.setCogsAccountId(cogs);
            e.setAdjustmentAccountId(adj);
            e.setInTransitAccountId(inv);
            orgs.put(o.code(), orgRepo.save(e));
        }

        Map<String, SubInventory> main = new LinkedHashMap<>();
        for (Map.Entry<String, InventoryOrg> oe : orgs.entrySet()) {
            InventoryOrg o = oe.getValue();
            if (o.isItemMaster()) continue;
            for (SubSpec s : SUBS) {
                SubInventory sub = new SubInventory();
                sub.setOrgId(o.getId());
                sub.setCode(s.code());
                sub.setName(s.name());
                sub.setType(s.type());
                sub.setQuantityTracked(s.tracked());
                sub.setAssetInventory(s.tracked());
                sub.setLocatorControl(s.loc());
                sub = subRepo.save(sub);
                if ("MAIN".equals(s.code())) main.put(oe.getKey(), sub);
            }
        }

        for (SubInventory sub : main.values()) {
            for (int aisle = 1; aisle <= 3; aisle++) {
                for (int rack = 1; rack <= 4; rack++) {
                    Locator loc = new Locator();
                    loc.setOrgId(sub.getOrgId());
                    loc.setSubInventoryId(sub.getId());
                    loc.setCode(String.format("A%d.R%02d.B01", aisle, rack));
                    loc.setDescription("Aisle " + aisle + ", rack " + rack);
                    locatorRepo.save(loc);
                }
            }
        }

        addNetwork(orgs.get("RWH").getId(), orgs.get("JWH").getId(), ShippingTransferType.InTransit, inv, 2);
        addNetwork(orgs.get("JWH").getId(), orgs.get("RWH").getId(), ShippingTransferType.InTransit, inv, 2);
        addNetwork(orgs.get("RWH").getId(), orgs.get("DMY").getId(), ShippingTransferType.Direct, null, 0);

        Map<String, Long> uoms = new HashMap<>();
        uomRepo.findAllByOrderByCodeAsc().forEach(u -> uoms.put(u.getCode(), u.getId()));
        Map<String, Long> cats = new HashMap<>();
        catRepo.findByCategorySetIdOrderByCodeAsc(invSet.getId()).forEach(ct -> cats.put(ct.getCode(), ct.getId()));

        List<String> stockOrgs = List.of("RWH", "JWH");
        for (ItemSpec i : ITEMS) {
            Item created = items.create(new ItemService.ItemInput(
                    List.of(i.code()), i.desc(), null, i.type(), "ACTIVE", uoms.get(i.uom()),
                    null, null, null, null, null, null, null, null, null, null, null, null,
                    "SA", i.barcode(), null, i.sizes() != null,
                    i.type() == ItemType.Service ? null : "VAT15",
                    c.legalEntityId, List.of(new ItemService.CategoryAssignInput(invSet.getId(), cats.get(i.cat())))
            ));
            List<Item> targets = i.sizes() != null
                    ? items.generateVariants(created.getId(), Map.of("SIZE", i.sizes())).created()
                    : List.of(created);
            if (i.type() != ItemType.Inventory) continue;
            BigDecimal reorder = i.min().multiply(new BigDecimal("1.5"));
            for (Item t : targets) {
                for (String orgCode : stockOrgs) {
                    items.assignOrg(t.getId(), new ItemService.ItemOrgInput(
                            orgs.get(orgCode).getId(), null, i.lot(), i.serial(), i.shelf(),
                            i.min(), i.max(), reorder, null, null, null, null,
                            main.get(orgCode).getId(), null, true
                    ));
                }
            }
        }
    }

    private void ensureCategory(long setId, String code, String desc) {
        if (catRepo.findByCategorySetIdAndCode(setId, code).isEmpty()) {
            Category c = new Category();
            c.setCategorySetId(setId);
            c.setCode(code);
            c.setDescription(desc);
            catRepo.save(c);
        }
    }

    private void addNetwork(long from, long to, ShippingTransferType type, Long inTransitAcct, int leadDays) {
        ShippingNetwork sn = new ShippingNetwork();
        sn.setFromOrgId(from);
        sn.setToOrgId(to);
        sn.setTransferType(type);
        sn.setFob(ShippingFob.Receipt);
        sn.setInTransitAccountId(inTransitAcct);
        sn.setIntransitLeadDays(leadDays);
        networkRepo.save(sn);
    }
}
