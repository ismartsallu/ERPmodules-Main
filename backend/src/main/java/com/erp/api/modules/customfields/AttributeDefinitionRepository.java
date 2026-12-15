package com.erp.api.modules.customfields;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AttributeDefinitionRepository extends JpaRepository<AttributeDefinition, Long> {
    List<AttributeDefinition> findByEntityTypeAndIsActiveTrueOrderBySortOrderAscIdAsc(String entityType);
    List<AttributeDefinition> findAllByOrderByEntityTypeAscSortOrderAsc();
}
