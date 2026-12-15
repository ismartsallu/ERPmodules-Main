package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ItemSubInventoryRepository extends JpaRepository<ItemSubInventory, Long> {
    List<ItemSubInventory> findByItemIdAndOrgId(long itemId, long orgId);
    List<ItemSubInventory> findByOrgIdAndSubInventoryIdAndMinQtyIsNotNull(long orgId, long subInventoryId);
    List<ItemSubInventory> findByOrgIdIn(Collection<Long> orgIds);
    Optional<ItemSubInventory> findByItemIdAndOrgIdAndSubInventoryId(long itemId, long orgId, long subInventoryId);
}
