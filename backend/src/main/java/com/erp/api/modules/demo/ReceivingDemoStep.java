package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.po.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Component
public class ReceivingDemoStep implements DemoStep {
    private final ReceivingService svc;
    private final PurchaseOrderRepository posRepo;
    private final PoLineRepository linesRepo;
    private final PoDistributionRepository distsRepo;
    private final SubInventoryRepository subsRepo;
    private final LocatorRepository locsRepo;
    private final ItemOrgRepository itemOrgsRepo;
    private final ReceivingTransactionRepository recvRepo;

    public ReceivingDemoStep(
            ReceivingService svc, PurchaseOrderRepository posRepo,
            PoLineRepository linesRepo, PoDistributionRepository distsRepo,
            SubInventoryRepository subsRepo, LocatorRepository locsRepo,
            ItemOrgRepository itemOrgsRepo, ReceivingTransactionRepository recvRepo
    ) {
        this.svc = svc;
        this.posRepo = posRepo;
        this.linesRepo = linesRepo;
        this.distsRepo = distsRepo;
        this.subsRepo = subsRepo;
        this.locsRepo = locsRepo;
        this.itemOrgsRepo = itemOrgsRepo;
        this.recvRepo = recvRepo;
    }

    @Override
    public int order() {
        return 150;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        LocalDate lastOpen = LocalDate.of(2026, 10, 28);
        List<PurchaseOrder> pos = posRepo.findByStatusAndType(PoStatus.Approved, PoType.Standard).stream()
                .sorted(Comparator.comparing(p -> p.getApprovedAt() != null ? p.getApprovedAt() : p.getCreatedAt()))
                .toList();

        int n = 0;
        for (PurchaseOrder po : pos) {
            List<PoLine> lines = linesRepo.findByPoIdOrderByLineNumberAsc(po.getId()).stream()
                    .filter(l -> l.getStatus() == PoLineStatus.Open)
                    .toList();
            if (lines.isEmpty()) continue;
            List<Long> lIds = lines.stream().map(PoLine::getId).toList();
            List<PoDistribution> dists = distsRepo.findByPoLineIdInOrderByIdAsc(lIds);
            Long org = dists.stream().map(PoDistribution::getDestinationOrgId).filter(Objects::nonNull).findFirst().orElse(null);
            if (org == null) continue;

            boolean partial = (++n % 5 == 0);
            Instant refTs = po.getApprovedAt() != null ? po.getApprovedAt() : po.getCreatedAt();
            LocalDate date = LocalDate.ofInstant(refTs, ZoneOffset.UTC).plusDays(7);
            if (date.isAfter(lastOpen)) date = lastOpen;

            SubInventory main = subsRepo.findByOrgId(org).stream()
                    .filter(s -> "MAIN".equals(s.getCode())).findFirst().orElseThrow();
            Long bin = main.getLocatorControl() == LocatorControl.None ? null
                    : locsRepo.findBySubInventoryIdOrderByCodeAsc(main.getId()).stream()
                            .findFirst().map(Locator::getId).orElse(null);

            List<Long> itemIds = lines.stream().map(PoLine::getItemId).filter(Objects::nonNull).distinct().toList();
            Map<Long, ItemOrg> controls = new HashMap<>();
            if (!itemIds.isEmpty()) {
                itemOrgsRepo.findByOrgIdAndItemIdIn(org, itemIds).forEach(io -> controls.put(io.getItemId(), io));
            }

            List<ReceivingService.ReceiptLineInput> inputs = new ArrayList<>();
            Map<Long, PoDistribution> distByLine = new HashMap<>();
            for (PoDistribution d : dists) distByLine.putIfAbsent(d.getPoLineId(), d);

            String poTail = po.getNumber().length() >= 5
                    ? po.getNumber().substring(po.getNumber().length() - 5) : po.getNumber();

            for (PoLine l : lines) {
                PoDistribution d = distByLine.get(l.getId());
                if (d == null || !org.equals(d.getDestinationOrgId())) continue;
                ItemOrg io = l.getItemId() == null ? null : controls.get(l.getItemId());
                boolean serial = io != null && io.getSerialControl() != SerialControl.None;
                if (serial) continue;
                BigDecimal q = partial ? l.getQuantity().divideToIntegralValue(BigDecimal.valueOf(2)) : l.getQuantity();
                if (q.compareTo(BigDecimal.ZERO) <= 0) continue;
                boolean lot = io != null && io.isLotControlled();
                List<InventoryEngine.TxnLotInput> lots = lot
                        ? List.of(new InventoryEngine.TxnLotInput("L" + poTail + "-" + l.getLineNumber(), null, q))
                        : null;
                Long subId = d.getSubInventoryId() != null ? d.getSubInventoryId() : main.getId();
                Long locId = d.getSubInventoryId() == null ? bin : null;
                inputs.add(new ReceivingService.ReceiptLineInput(l.getId(), d.getId(), q, subId, locId, lots, null, null));
            }
            if (inputs.isEmpty()) continue;

            ReceivingService.CreateReceiptResult res = svc.create(new ReceivingService.ReceiptInput(
                    po.getSupplierId(), org, date, "PS-" + po.getNumber(), inputs, true, null
            ));
            Map<Long, PoLine> lineMap = new HashMap<>();
            for (PoLine l : lines) lineMap.put(l.getId(), l);

            for (ReceivingTransaction recv : recvRepo.findByReceiptIdOrderByIdAsc(res.receiptId())) {
                if (recv.getType() != ReceivingTxnType.Receive) continue;
                PoLine line = lineMap.get(recv.getPoLineId());
                if (line == null || line.getRouting() == ReceiptRouting.Direct) continue;
                if (line.getRouting() == ReceiptRouting.Inspection) {
                    svc.accept(new ReceivingService.InspectInput(recv.getId(), recv.getQuantity(), null, "Inspected OK", date));
                }
                ItemOrg io = line.getItemId() == null ? null : controls.get(line.getItemId());
                boolean lot = io != null && io.isLotControlled();
                List<InventoryEngine.TxnLotInput> lots = lot
                        ? List.of(new InventoryEngine.TxnLotInput("L" + poTail + "-" + line.getLineNumber(), null, recv.getQuantity().setScale(4, RoundingMode.HALF_UP)))
                        : null;
                Long dSub = recv.getSubInventoryId() != null ? recv.getSubInventoryId() : main.getId();
                Long dLoc = recv.getSubInventoryId() == null ? bin : recv.getLocatorId();
                svc.deliver(new ReceivingService.DeliverInput(recv.getId(), recv.getQuantity(), dSub, dLoc, lots, null, date));
            }
        }
    }
}
