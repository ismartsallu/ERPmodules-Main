package com.erp.api.modules.common;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LookupValueRepository extends JpaRepository<LookupValue, Long> {
    boolean existsByTypeId(long typeId);
    List<LookupValue> findByTypeIdOrderBySortOrderAscCodeAsc(long typeId);
    List<LookupValue> findByTypeIdAndIsActiveTrueOrderBySortOrderAscCodeAsc(long typeId);
}
