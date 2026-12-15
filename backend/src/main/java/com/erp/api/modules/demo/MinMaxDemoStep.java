package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.po.Supplier;
import com.erp.api.modules.po.SupplierRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Component
public class MinMaxDemoStep implements DemoStep {
    private record Pick(String code, BigDecimal lot, BigDecimal minOrder) {}

    private static final List<Pick> PICKS = List.of(
            new Pick("PPE-HLM-WHT", BigDecimal.TEN, null),
            new Pick("PPE-GOG", null, BigDecimal.valueOf(50)),
            new Pick("SPM-BRG-6205", BigDecimal.valueOf(25), null),
            new Pick("SPE-MCB-32A", null, null),
            new Pick("OFC-PPR-A4", BigDecimal.valueOf(50), null)
    );

    private final MinMaxService svc;
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final ItemRepository itemRepo;
    private final ItemOrgRepository itemOrgRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final ItemSubInventoryRepository itemSubRepo;
    private final ReplenishmentSourceRepository srcRepo;
    private final SupplierRepository supRepo;

    public MinMaxDemoStep(
            MinMaxService svc, InventoryOrgRepository orgRepo, SubInventoryRepository subRepo,
            ItemRepository itemRepo, ItemOrgRepository itemOrgRepo,
            OnHandBalanceRepository onHandRepo, ItemSubInventoryRepository itemSubRepo,
            ReplenishmentSourceRepository srcRepo, SupplierRepository supRepo
    ) {
        this.svc = svc;
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.itemRepo = itemRepo;
        this.itemOrgRepo = itemOrgRepo;
        this.onHandRepo = onHandRepo;
        this.itemSubRepo = itemSubRepo;
        this.srcRepo = srcRepo;
        this.supRepo = supRepo;
    }

    @Override
    public int order() {
        return 210;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        InventoryOrg org = orgRepo.findByCode("RWH").orElseThrow();
        InventoryOrg jwh = orgRepo.findByCode("JWH").orElseThrow();
        Map<String, Long> subs = new HashMap<>();
        subRepo.findByOrgId(org.getId()).forEach(s -> subs.put(s.getCode(), s.getId()));

        List<String> codes = PICKS.stream().map(Pick::code).toList();
        Map<String, Long> items = new HashMap<>();
        itemRepo.findByCodeIn(codes).forEach(i -> items.put(i.getCode(), i.getId()));
        Collection<Long> ids = items.values();

        Map<Long, BigDecimal> onHand = new HashMap<>();
        for (OnHandBalance b : onHandRepo.findByOrgIdAndItemIdIn(org.getId(), ids)) {
            onHand.merge(b.getItemId(), b.getQuantity(), BigDecimal::add);
        }
        Map<Long, ItemOrg> links = new HashMap<>();
        itemOrgRepo.findByOrgIdAndItemIdIn(org.getId(), ids).forEach(io -> links.put(io.getItemId(), io));

        for (Pick p : PICKS) {
            long itemId = items.get(p.code());
            ItemOrg io = links.get(itemId);
            BigDecimal oh = onHand.getOrDefault(itemId, BigDecimal.ZERO).setScale(0, RoundingMode.FLOOR);
            io.setMinQty(oh.add(BigDecimal.valueOf(20)));
            io.setMaxQty(oh.add(BigDecimal.valueOf(120)));
            io.setFixedLotMultiple(p.lot());
            io.setMinOrderQty(p.minOrder());
            itemOrgRepo.save(io);
        }

        for (String code : List.of("PPE-HLM-WHT", "SPE-MCB-32A")) {
            ItemSubInventory isi = new ItemSubInventory();
            isi.setItemId(items.get(code));
            isi.setOrgId(org.getId());
            isi.setSubInventoryId(subs.get("RECV"));
            isi.setMinQty(BigDecimal.valueOf(20));
            isi.setMaxQty(BigDecimal.valueOf(60));
            itemSubRepo.save(isi);
        }

        Long supplierId = supRepo.findAll().stream().map(Supplier::getId).min(Long::compareTo).orElse(null);

        ReplenishmentSource supSrc = new ReplenishmentSource();
        supSrc.setOrgId(org.getId());
        supSrc.setSourceType(ReplenishmentSourceType.Supplier);
        supSrc.setSupplierId(supplierId);
        srcRepo.save(supSrc);

        ReplenishmentSource orgSrc = new ReplenishmentSource();
        orgSrc.setOrgId(org.getId());
        orgSrc.setItemId(items.get("OFC-PPR-A4"));
        orgSrc.setSourceType(ReplenishmentSourceType.Organization);
        orgSrc.setSourceOrgId(jwh.getId());
        srcRepo.save(orgSrc);

        ReplenishmentSource subSrc = new ReplenishmentSource();
        subSrc.setOrgId(org.getId());
        subSrc.setSubInventoryId(subs.get("RECV"));
        subSrc.setSourceType(ReplenishmentSourceType.SubInventory);
        subSrc.setSourceSubInventoryId(subs.get("MAIN"));
        srcRepo.save(subSrc);

        svc.run(new MinMaxService.MinMaxRunInput(org.getId(), MinMaxLevel.Organization, null, true, true));
        svc.run(new MinMaxService.MinMaxRunInput(org.getId(), MinMaxLevel.SubInventory, subs.get("RECV"), true, true));
    }
}
