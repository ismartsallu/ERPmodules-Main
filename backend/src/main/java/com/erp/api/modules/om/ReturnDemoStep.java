package com.erp.api.modules.om;

import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.modules.inv.SubInventory;
import com.erp.api.modules.inv.SubInventoryRepository;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

@Component
public class ReturnDemoStep implements DemoStep {
    private final ReturnService returns;
    private final SalesOrderRepository orders;
    private final SalesOrderLineRepository lines;
    private final SubInventoryRepository subs;

    public ReturnDemoStep(
            ReturnService returns,
            SalesOrderRepository orders,
            SalesOrderLineRepository lines,
            SubInventoryRepository subs
    ) {
        this.returns = returns;
        this.orders = orders;
        this.lines = lines;
        this.subs = subs;
    }

    @Override
    public int order() {
        return 280;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        List<SalesOrder> candidates = orders.findAll().stream()
                .filter(o -> o.getCategory() == OrderCategory.Order && o.getStatus() == SalesOrderStatus.Closed)
                .sorted(Comparator.comparingLong(SalesOrder::getId))
                .toList();
        if (candidates.isEmpty()) return;

        SalesOrder orig = candidates.get(0);
        List<SalesOrderLine> shippedLines = lines.findBySalesOrderIdOrderByLineNumberAsc(orig.getId()).stream()
                .filter(l -> l.getQuantityShipped().compareTo(BigDecimal.valueOf(2)) >= 0)
                .toList();
        if (shippedLines.isEmpty()) return;

        SalesOrderLine targetLine = shippedLines.get(0);
        Long retSubId = subs.findByOrgId(orig.getWarehouseId()).stream()
                .filter(s -> "RET".equals(s.getCode()) && s.isQuantityTracked())
                .findFirst().map(SubInventory::getId).orElse(null);

        try {
            Map<String, Object> created = returns.create(new ReturnService.ReturnInput(
                    orig.getId(), orig.getCustomerId(), null, orig.getWarehouseId(), retSubId,
                    "Customer return for outer-carton damage",
                    List.of(new ReturnService.ReturnLineInput(
                            targetLine.getId(), null, null, BigDecimal.valueOf(2),
                            null, "Damaged packaging on delivery", null
                    ))
            ), c.d(10, 26));
            long rmaId = ((Number) created.get("id")).longValue();
            returns.book(rmaId);
            List<SalesOrderLine> rmaLines = lines.findBySalesOrderIdOrderByLineNumberAsc(rmaId);
            if (!rmaLines.isEmpty()) {
                returns.receive(rmaId, new ReturnService.ReceiveInput(List.of(
                        new ReturnService.ReceiveLineInput(
                                rmaLines.get(0).getId(), BigDecimal.valueOf(2), retSubId,
                                null, null, null, null, "Damaged carton - restockable inner unit"
                        )
                )), c.d(10, 26));
            }
        } catch (DomainException ignored) {
        }
    }
}
