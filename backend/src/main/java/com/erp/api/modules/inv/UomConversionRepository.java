package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UomConversionRepository extends JpaRepository<UomConversion, Long> {
    List<UomConversion> findAllByOrderByIdAsc();
    List<UomConversion> findByItemId(Long itemId);
    boolean existsByItemIdAndFromUomIdAndToUomId(Long itemId, long fromUomId, long toUomId);
}
