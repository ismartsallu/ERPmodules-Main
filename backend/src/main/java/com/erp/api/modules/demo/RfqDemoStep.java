package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.po.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Component
public class RfqDemoStep implements DemoStep {
    private final RfqService svc;
    private final SupplierRepository supRepo;
    private final SupplierSiteRepository siteRepo;
    private final RequisitionRepository reqRepo;
    private final RequisitionLineRepository reqLinesRepo;
    private final RfqLineRepository rfqLinesRepo;
    private final ItemRepository itemRepo;
    private final InventoryOrgRepository orgRepo;

    public RfqDemoStep(
            RfqService svc, SupplierRepository supRepo, SupplierSiteRepository siteRepo,
            RequisitionRepository reqRepo, RequisitionLineRepository reqLinesRepo,
            RfqLineRepository rfqLinesRepo, ItemRepository itemRepo, InventoryOrgRepository orgRepo
    ) {
        this.svc = svc;
        this.supRepo = supRepo;
        this.siteRepo = siteRepo;
        this.reqRepo = reqRepo;
        this.reqLinesRepo = reqLinesRepo;
        this.rfqLinesRepo = rfqLinesRepo;
        this.itemRepo = itemRepo;
        this.orgRepo = orgRepo;
    }

    @Override
    public int order() {
        return 145;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        long ou = c.operatingUnits.get("ANT-RUH");

        Set<Long> sarActiveSups = new HashSet<>();
        supRepo.findAll().stream()
                .filter(s -> s.getStatus() == SupplierStatus.Active && !s.isOnHold() && "SAR".equals(s.getCurrency()))
                .forEach(s -> sarActiveSups.add(s.getId()));
        List<Long> sups = siteRepo.findAll().stream()
                .filter(x -> x.getOperatingUnitId() == ou && x.isPurchasing() && x.isActive() && sarActiveSups.contains(x.getSupplierId()))
                .map(SupplierSite::getSupplierId)
                .distinct()
                .sorted()
                .toList();
        if (sups.size() < 5) return;

        Requisition req = reqRepo.findAll().stream()
                .filter(r -> "Bearings for pump maintenance programme".equals(r.getDescription()) && r.getStatus() == RequisitionStatus.Approved)
                .findFirst().orElse(null);
        if (req != null) {
            List<Long> reqLines = reqLinesRepo.findByRequisitionIdOrderByLineNumberAsc(req.getId()).stream()
                    .map(RequisitionLine::getId).toList();
            Map<String, Object> rfq = svc.create(new RfqService.RfqInput(
                    ou, "Bearings for pump maintenance programme", today.minusDays(5),
                    "Three suppliers invited; quotes valid 30 days.", reqLines, null, sups.subList(0, 3)
            ));
            long rfqId = ((Number) rfq.get("id")).longValue();
            svc.issue(rfqId);
            List<RfqLine> ls = rfqLinesRepo.findByRfqIdOrderByLineNumberAsc(rfqId);
            double[][] offers = {{14.0, 38.0, 7}, {14.6, 38.5, 5}, {15.2, 41.0, 10}};
            for (int i = 0; i < 3; i++) {
                svc.enterQuote(rfqId, sups.get(i), new RfqService.QuoteInput(
                        "SAR", null, null, today.plusDays(30), null,
                        List.of(
                                new RfqService.QuoteLineInput(ls.get(0).getId(), BigDecimal.valueOf(offers[i][0]), (int) offers[i][2]),
                                new RfqService.QuoteLineInput(ls.get(1).getId(), BigDecimal.valueOf(offers[i][1]), (int) offers[i][2])
                        )
                ));
            }
            svc.award(rfqId, new RfqService.AwardInput(sups.get(0), null, null));
            svc.createPos(rfqId);
        }

        long glv = itemRepo.findByCode("PPE-GLV-NIT").orElseThrow().getId();
        long gog = itemRepo.findByCode("PPE-GOG").orElseThrow().getId();
        long rwh = orgRepo.findByCode("RWH").orElseThrow().getId();
        Map<String, Object> open = svc.create(new RfqService.RfqInput(
                ou, "Site PPE: gloves and goggles", today.plusDays(10), "Awaiting supplier quotes.", null,
                List.of(
                        new RfqService.RfqLineInput(glv, null, null, BigDecimal.valueOf(100), today.plusDays(30), rwh, null, null),
                        new RfqService.RfqLineInput(gog, null, null, BigDecimal.valueOf(80), today.plusDays(30), rwh, null, null)
                ),
                sups.subList(2, 5)
        ));
        svc.issue(((Number) open.get("id")).longValue());
    }
}
