package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.po.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Component
public class BlanketDemoStep implements DemoStep {
    private final PoService svc;
    private final PurchaseOrderRepository posRepo;
    private final PoLineRepository linesRepo;
    private final SupplierRepository supsRepo;
    private final SupplierSiteRepository sitesRepo;
    private final InventoryOrgRepository orgsRepo;
    private final ItemRepository itemsRepo;

    public BlanketDemoStep(
            PoService svc, PurchaseOrderRepository posRepo, PoLineRepository linesRepo,
            SupplierRepository supsRepo, SupplierSiteRepository sitesRepo,
            InventoryOrgRepository orgsRepo, ItemRepository itemsRepo
    ) {
        this.svc = svc;
        this.posRepo = posRepo;
        this.linesRepo = linesRepo;
        this.supsRepo = supsRepo;
        this.sitesRepo = sitesRepo;
        this.orgsRepo = orgsRepo;
        this.itemsRepo = itemsRepo;
    }

    @Override
    public int order() {
        return 147;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        Supplier sup = supsRepo.findAll().stream()
                .filter(s -> "Saudi Office Pro Trading".equals(s.getName()))
                .findFirst().orElseThrow();
        long ou = c.operatingUnits.get("ANT-RUH");
        SupplierSite site = sitesRepo.findAll().stream()
                .filter(x -> x.getSupplierId() == sup.getId() && x.getOperatingUnitId() == ou)
                .findFirst().orElseThrow();
        long rwh = orgsRepo.findByCode("RWH").orElseThrow().getId();
        Map<String, Long> items = new HashMap<>();
        itemsRepo.findAll().forEach(i -> items.put(i.getCode(), i.getId()));
        long buyer = c.users.get("buyer@demo.local");

        LocalDate start = c.d(6, 25);
        List<PoService.PoLineInput> agrInputs = List.of(
                agrLine(items.get("OFC-PPR-A4"), 5000, 11.5),
                agrLine(items.get("OFC-PEN-BLU"), 0, 8),
                agrLine(items.get("OFC-TNR-85A"), 100, 285)
        );
        Map<String, Object> created = svc.create(new PoService.PurchaseOrderInput(
                ou, PoType.Blanket, sup.getId(), site.getId(), null, null, null, null,
                "Office supplies blanket agreement", null, new BigDecimal("100000"),
                start.plusYears(1).minusDays(1), null, null, agrInputs
        ), start);
        long bId = ((Number) created.get("id")).longValue();
        PurchaseOrder blanket = posRepo.findById(bId).orElseThrow();
        blanket.setBuyerUserId(buyer);
        posRepo.save(blanket);
        svc.approveDemo(bId, start);

        Map<Long, PoLine> agrByItem = new HashMap<>();
        linesRepo.findByPoIdOrderByLineNumberAsc(bId).forEach(l -> {
            if (l.getItemId() != null) agrByItem.put(l.getItemId(), l);
        });

        release(c, blanket, site.getId(), rwh, buyer, items, agrByItem, c.d(8, 18),
                Map.of("OFC-PPR-A4", BigDecimal.valueOf(400)));
        release(c, blanket, site.getId(), rwh, buyer, items, agrByItem, c.d(10, 6),
                Map.of("OFC-PEN-BLU", BigDecimal.valueOf(500), "OFC-TNR-85A", BigDecimal.valueOf(10)));
    }

    private PoService.PoLineInput agrLine(long itemId, double qty, double price) {
        return new PoService.PoLineInput(
                null, itemId, null, null, null,
                BigDecimal.valueOf(qty), BigDecimal.valueOf(price),
                null, null, null, null, null, null, null, null, null, null, null
        );
    }

    private void release(
            DemoContext c, PurchaseOrder blanket, long siteId, long rwh, long buyer,
            Map<String, Long> items, Map<Long, PoLine> agrByItem,
            LocalDate date, Map<String, BigDecimal> picks
    ) {
        List<PoService.PoLineInput> relInputs = new ArrayList<>();
        picks.forEach((code, qty) -> {
            PoLine bl = agrByItem.get(items.get(code));
            relInputs.add(new PoService.PoLineInput(
                    null, bl.getItemId(), bl.getCategoryId(), bl.getDescription(), bl.getUomId(),
                    qty, bl.getUnitPrice(), bl.getTaxCode(), date.plusDays(14),
                    bl.getRouting(), bl.getReceiptTolerancePercent(), bl.getToleranceAction(),
                    null, rwh, null, null, null, bl.getId()
            ));
        });
        Map<String, Object> rel = svc.create(new PoService.PurchaseOrderInput(
                blanket.getOperatingUnitId(), PoType.Standard, blanket.getSupplierId(), siteId,
                null, null, null, null, "Release against " + blanket.getNumber(), null,
                null, null, blanket.getId(), null, relInputs
        ), date);
        long relId = ((Number) rel.get("id")).longValue();
        PurchaseOrder po = posRepo.findById(relId).orElseThrow();
        po.setBuyerUserId(buyer);
        posRepo.save(po);
        svc.approveDemo(relId, date);
    }
}
