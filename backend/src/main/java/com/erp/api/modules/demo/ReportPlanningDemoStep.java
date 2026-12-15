package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class ReportPlanningDemoStep implements DemoStep {
    private static final String[][] PLAN = {
            {"PPE-HLM-WHT", "E", "FAST"},
            {"PPE-BOOT", "E", "FAST"},
            {"PPE-GLV-NIT", "V", "FAST"},
            {"SPM-BRG-6205", "V", "MEDIUM"},
            {"SPM-PUMP-2HP", "V", "SLOW"},
            {"SPE-MTR-5KW", "D", "SLOW"},
            {"OFC-PPR-A4", "D", "FAST"},
            {"OFC-TNR-85A", "D", "MEDIUM"}
    };

    private final ItemRepository itemRepo;
    private final ItemPlanningRepository planningRepo;

    public ReportPlanningDemoStep(ItemRepository itemRepo, ItemPlanningRepository planningRepo) {
        this.itemRepo = itemRepo;
        this.planningRepo = planningRepo;
    }

    @Override
    public int order() {
        return 220;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        List<String> codes = Arrays.stream(PLAN).map(p -> p[0]).toList();
        Map<String, Long> items = new HashMap<>();
        itemRepo.findByCodeIn(codes).forEach(i -> items.put(i.getCode(), i.getId()));
        for (String[] p : PLAN) {
            Long id = items.get(p[0]);
            if (id != null && planningRepo.findByItemId(id).isEmpty()) {
                ItemPlanning ip = new ItemPlanning();
                ip.setItemId(id);
                ip.setEvdClass(p[1]);
                ip.setMovementCode(p[2]);
                planningRepo.save(ip);
            }
        }
    }
}
