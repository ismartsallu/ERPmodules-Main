package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ItemSubstituteRepository extends JpaRepository<ItemSubstitute, Long> {
    List<ItemSubstitute> findByItemIdOrReciprocalTrueAndSubstituteItemId(long itemId, long substituteItemId);
}
