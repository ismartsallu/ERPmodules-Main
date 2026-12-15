package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ItemCategoryRepository extends JpaRepository<ItemCategory, ItemCategoryId> {
    List<ItemCategory> findByItemId(long itemId);
    List<ItemCategory> findByItemIdIn(Collection<Long> itemIds);
    List<ItemCategory> findByCategoryId(long categoryId);
    List<ItemCategory> findByCategoryIdIn(Collection<Long> categoryIds);
}
