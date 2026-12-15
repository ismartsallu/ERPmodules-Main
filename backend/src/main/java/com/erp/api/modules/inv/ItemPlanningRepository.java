package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ItemPlanningRepository extends JpaRepository<ItemPlanning, Long> {
    Optional<ItemPlanning> findByItemId(long itemId);
    List<ItemPlanning> findByItemIdIn(Collection<Long> itemIds);
    List<ItemPlanning> findByEvdClassIsNotNull();
}
