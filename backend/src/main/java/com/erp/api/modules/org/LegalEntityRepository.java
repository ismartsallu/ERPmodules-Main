package com.erp.api.modules.org;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LegalEntityRepository extends JpaRepository<LegalEntity, Long> {
    List<LegalEntity> findAllByOrderByIdAsc();
    Optional<LegalEntity> findByCode(String code);
}
