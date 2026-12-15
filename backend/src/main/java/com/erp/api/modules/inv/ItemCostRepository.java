package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ItemCostRepository extends JpaRepository<ItemCost, ItemCostId> {
    List<ItemCost> findByCostPool(String costPool);
    List<ItemCost> findByCostPoolAndItemIdIn(String costPool, Collection<Long> itemIds);
    List<ItemCost> findByCostPoolIn(Collection<String> costPools);
}
