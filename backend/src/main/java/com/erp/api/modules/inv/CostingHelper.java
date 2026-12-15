package com.erp.api.modules.inv;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CostingHelper {
    private final ItemCostRepository itemCostRepo;
    private final InventoryOrgRepository orgRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final SubInventoryRepository subRepo;

    public CostingHelper(ItemCostRepository itemCostRepo, InventoryOrgRepository orgRepo,
                         OnHandBalanceRepository onHandRepo, SubInventoryRepository subRepo) {
        this.itemCostRepo = itemCostRepo;
        this.orgRepo = orgRepo;
        this.onHandRepo = onHandRepo;
        this.subRepo = subRepo;
    }

    public static String pool(InventoryOrg o) {
        return o.getCostGroup() != null ? o.getCostGroup() : "ORG:" + o.getId();
    }

    public static boolean valued(SubInventory s) {
        return s.isQuantityTracked() && s.isAssetInventory();
    }

    public static BigDecimal newAverage(BigDecimal oldQty, BigDecimal oldAvg, BigDecimal qty, BigDecimal cost) {
        if (oldQty.compareTo(BigDecimal.ZERO) <= 0) return cost;
        BigDecimal total = oldQty.multiply(oldAvg).add(qty.multiply(cost));
        return total.divide(oldQty.add(qty), 6, RoundingMode.HALF_UP);
    }

    public BigDecimal avg(String pool, long itemId) {
        return itemCostRepo.findById(new ItemCostId(pool, itemId)).map(ItemCost::getUnitCost).orElse(BigDecimal.ZERO);
    }

    @Transactional
    public void setAvg(String pool, long itemId, BigDecimal cost) {
        ItemCost c = itemCostRepo.findById(new ItemCostId(pool, itemId)).orElseGet(() -> {
            ItemCost nc = new ItemCost();
            nc.setCostPool(pool);
            nc.setItemId(itemId);
            return nc;
        });
        c.setUnitCost(cost);
        c.setUpdatedAt(Instant.now());
        itemCostRepo.save(c);
    }

    public List<Long> poolOrgIds(String pool) {
        if (pool.startsWith("ORG:")) return List.of(Long.parseLong(pool.substring(4)));
        return orgRepo.findByCostGroup(pool).stream().map(InventoryOrg::getId).toList();
    }

    public BigDecimal poolQty(String pool, long itemId) {
        List<Long> orgs = poolOrgIds(pool);
        if (orgs.isEmpty()) return BigDecimal.ZERO;
        Set<Long> valuedSubs = subRepo.findByOrgIdIn(orgs).stream()
                .filter(CostingHelper::valued)
                .map(SubInventory::getId)
                .collect(Collectors.toSet());
        return onHandRepo.findByItemIdAndOrgIdIn(itemId, orgs).stream()
                .filter(h -> valuedSubs.contains(h.getSubInventoryId()))
                .map(OnHandBalance::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
