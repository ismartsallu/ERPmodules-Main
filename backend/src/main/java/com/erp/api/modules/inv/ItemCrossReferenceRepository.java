package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ItemCrossReferenceRepository extends JpaRepository<ItemCrossReference, Long> {
    List<ItemCrossReference> findByItemIdOrderByTypeAscValueAsc(long itemId);
    Optional<ItemCrossReference> findByTypeAndValueAndIsActiveTrue(CrossRefType type, String value);
}
