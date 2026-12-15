package com.erp.api.modules.om;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PriceListLineRepository extends JpaRepository<PriceListLine, Long> {
    List<PriceListLine> findByPriceListIdOrderByItemIdAscMinQuantityAscEffectiveFromAsc(long priceListId);
}
