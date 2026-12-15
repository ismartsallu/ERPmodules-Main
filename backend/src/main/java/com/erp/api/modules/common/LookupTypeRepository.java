package com.erp.api.modules.common;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LookupTypeRepository extends JpaRepository<LookupType, Long> {
    Optional<LookupType> findByCode(String code);
    boolean existsByCode(String code);
    List<LookupType> findAllByOrderByCodeAsc();
}
