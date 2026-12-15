package com.erp.api.modules.customfields;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AttributeValuesRepository extends JpaRepository<AttributeValues, Long> {
    Optional<AttributeValues> findByEntityTypeAndEntityId(String entityType, long entityId);
}
