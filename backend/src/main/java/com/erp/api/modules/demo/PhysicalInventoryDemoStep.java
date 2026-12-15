package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

@Component
public class PhysicalInventoryDemoStep implements DemoStep {
    private final PhysicalInventoryService svc;
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final PhysicalTagRepository tagRepo;

    public PhysicalInventoryDemoStep(
            PhysicalInventoryService svc,
            InventoryOrgRepository orgRepo,
            SubInventoryRepository subRepo,
            PhysicalTagRepository tagRepo
    ) {
        this.svc = svc;
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.tagRepo = tagRepo;
    }

    @Override
    public int order() {
        return 200;
    }

    @Override
    public void run(DemoContext c) {
        long rwh = orgRepo.findByCode("RWH").orElseThrow().getId();
        long jwh = orgRepo.findByCode("JWH").orElseThrow().getId();
        long rwhMain = subRepo.findByOrgId(rwh).stream().filter(s -> "MAIN".equals(s.getCode())).findFirst().orElseThrow().getId();
        long jwhMain = subRepo.findByOrgId(jwh).stream().filter(s -> "MAIN".equals(s.getCode())).findFirst().orElseThrow().getId();

        // Completed Riyadh count
        c.actAs(c.users.get("store@demo.local"));
        PhysicalInventory done = svc.create(new PhysicalInventoryService.PhysicalInventoryInput(
                rwh, "Riyadh main store - October cycle", false, List.of(rwhMain),
                true, BigDecimal.valueOf(60), BigDecimal.valueOf(5000)
        ));
        svc.generate(done.getId(), new PhysicalInventoryService.PhysicalGenerateInput(
                c.d(10, 28), null, null, null, null, null, null, null, "item"
        ));
        List<PhysicalTag> tags = tagRepo.findByPhysicalInventoryIdOrderByTagNumberAsc(done.getId());
        List<PhysicalTag> plain = tags.stream()
                .filter(t -> "".equals(t.getLotNumber()) && t.getSerialNumber() == null)
                .toList();
        List<PhysicalInventoryService.PhysicalBulkLine> bulkLines = new ArrayList<>();
        for (PhysicalTag t : tags) {
            int i = plain.indexOf(t);
            BigDecimal qty = switch (i) {
                case 0, 1 -> t.getSystemQuantity().subtract(BigDecimal.ONE);
                case 2, 3 -> t.getSystemQuantity().add(BigDecimal.valueOf(2));
                case 4 -> BigDecimal.ZERO;
                default -> t.getSystemQuantity();
            };
            bulkLines.add(new PhysicalInventoryService.PhysicalBulkLine(
                    t.getId(), null, qty.max(BigDecimal.ZERO), null,
                    i == 1 ? PhysicalAdjustmentType.Damaged : null
            ));
        }
        svc.bulkCount(done.getId(), new PhysicalInventoryService.PhysicalBulkCountInput(bulkLines));

        c.actAs(c.users.get("finmgr@demo.local"));
        for (PhysicalTag t : tagRepo.findByPhysicalInventoryIdOrderByTagNumberAsc(done.getId())) {
            if (t.getApprovalStatus() == PhysicalApprovalStatus.Pending) {
                svc.approve(done.getId(), t.getId(), new PhysicalInventoryService.PhysicalApprovalInput(
                        true, "Recounted on the shelf; write-off accepted."
                ));
            }
        }
        c.actAs(c.users.get("store@demo.local"));
        svc.post(done.getId());

        // Open Jeddah count
        PhysicalInventory open = svc.create(new PhysicalInventoryService.PhysicalInventoryInput(
                jwh, "Jeddah main store - annual count", false, List.of(jwhMain),
                false, BigDecimal.TEN, BigDecimal.valueOf(500)
        ));
        svc.generate(open.getId(), new PhysicalInventoryService.PhysicalGenerateInput(
                c.d(10, 29), null, null, null, null, null, null, null, "subinventory"
        ));
        List<PhysicalInventoryService.PhysicalBulkLine> first = tagRepo.findByPhysicalInventoryIdOrderByTagNumberAsc(open.getId()).stream()
                .limit(3)
                .map(t -> new PhysicalInventoryService.PhysicalBulkLine(t.getId(), null, t.getSystemQuantity(), null, null))
                .toList();
        svc.bulkCount(open.getId(), new PhysicalInventoryService.PhysicalBulkCountInput(first));
    }
}
