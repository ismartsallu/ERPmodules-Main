package com.erp.api.modules.om;

import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

@Component
public class FulfilDemoStep implements DemoStep {
    private final FulfilService fulfil;
    private final SalesOrderRepository orders;

    public FulfilDemoStep(FulfilService fulfil, SalesOrderRepository orders) {
        this.fulfil = fulfil;
        this.orders = orders;
    }

    @Override
    public int order() {
        return 270;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        List<SalesOrder> booked = orders.findAll().stream()
                .filter(o -> o.getCategory() == OrderCategory.Order && o.getStatus() == SalesOrderStatus.Booked)
                .sorted(Comparator.comparingLong(SalesOrder::getId))
                .toList();
        if (booked.isEmpty()) return;

        // Ship & auto-invoice the first two booked orders in Sept/Oct (leaving one booked/picked for open backlog)
        int limit = Math.min(2, booked.size());
        for (int idx = 0; idx < limit; idx++) {
            SalesOrder o = booked.get(idx);
            try {
                FulfilService.ReleaseResult rel = fulfil.pickRelease(
                        new FulfilService.PickReleaseInput(o.getId(), null, null, null));
                LocalDate shipDate = o.getOrderDate().plusDays(4);
                if (shipDate.isAfter(c.d(10, 24))) shipDate = c.d(10, 24);
                for (FulfilService.ReleasedDelivery d : rel.deliveries()) {
                    fulfil.pickConfirm(d.id(), null);
                    fulfil.ship(d.id(), new FulfilService.ShipInput(
                            shipDate, idx == 0 ? "SMSA Express" : "Aramex Freight", "WB-" + d.number()
                    ));
                }
            } catch (DomainException ignored) {
            }
        }
    }
}
