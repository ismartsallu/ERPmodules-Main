package com.erp.api.modules.inv;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class InvValuationHelper {
    public record ValuationRow(long itemId, long subInventoryId, BigDecimal quantity, BigDecimal unitCost, BigDecimal value) {}

    private final OnHandBalanceRepository onHandRepo;
    private final ItemCostRepository costRepo;
    private final InventoryOrgRepository orgRepo;
    private final MaterialTransactionRepository matTxnRepo;

    public InvValuationHelper(OnHandBalanceRepository onHandRepo, ItemCostRepository costRepo,
                              InventoryOrgRepository orgRepo, MaterialTransactionRepository matTxnRepo) {
        this.onHandRepo = onHandRepo;
        this.costRepo = costRepo;
        this.orgRepo = orgRepo;
        this.matTxnRepo = matTxnRepo;
    }

    public List<ValuationRow> asOf(InventoryOrg org, LocalDate asOf) {
        if (!asOf.isBefore(InvInquiryHelper.today())) {
            String pool = CostingHelper.pool(org);
            Map<String, BigDecimal> qty = new LinkedHashMap<>();
            for (OnHandBalance o : onHandRepo.findByOrgId(org.getId())) {
                qty.merge(o.getItemId() + ":" + o.getSubInventoryId(), o.getQuantity(), BigDecimal::add);
            }
            Map<Long, BigDecimal> costs = new HashMap<>();
            costRepo.findByCostPool(pool).forEach(c -> costs.put(c.getItemId(), c.getUnitCost()));
            List<ValuationRow> rows = new ArrayList<>();
            for (var e : qty.entrySet()) {
                if (e.getValue().compareTo(BigDecimal.ZERO) <= 0) continue;
                String[] parts = e.getKey().split(":");
                long itemId = Long.parseLong(parts[0]);
                long subId = Long.parseLong(parts[1]);
                rows.add(value(itemId, subId, e.getValue(), costs.getOrDefault(itemId, BigDecimal.ZERO)));
            }
            return rows;
        }
        List<Long> poolOrgs = org.getCostGroup() == null
                ? List.of(org.getId())
                : orgRepo.findByCostGroup(org.getCostGroup()).stream().map(InventoryOrg::getId).toList();
        Map<String, BigDecimal> replayed = new LinkedHashMap<>();
        for (MaterialTransaction t : matTxnRepo.findByOrgIdAndTransactionDateLessThanEqualOrderByTransactionDateAscIdAsc(org.getId(), asOf)) {
            replayed.merge(t.getItemId() + ":" + t.getSubInventoryId(), t.getQuantity(), BigDecimal::add);
        }
        Map<Long, BigDecimal> lastCost = new HashMap<>();
        for (MaterialTransaction t : matTxnRepo.findByOrgIdInAndTransactionDateLessThanEqualOrderByTransactionDateAscIdAsc(poolOrgs, asOf)) {
            lastCost.put(t.getItemId(), t.getNewAverageCost());
        }
        List<ValuationRow> rows = new ArrayList<>();
        for (var e : replayed.entrySet()) {
            if (e.getValue().compareTo(BigDecimal.ZERO) <= 0) continue;
            String[] parts = e.getKey().split(":");
            long itemId = Long.parseLong(parts[0]);
            long subId = Long.parseLong(parts[1]);
            rows.add(value(itemId, subId, e.getValue(), lastCost.getOrDefault(itemId, BigDecimal.ZERO)));
        }
        return rows;
    }

    private static ValuationRow value(long itemId, long subId, BigDecimal qty, BigDecimal cost) {
        return new ValuationRow(itemId, subId, qty, cost, qty.multiply(cost).setScale(2, RoundingMode.HALF_UP));
    }
}
