package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ChecklistTemplateRepository extends JpaRepository<ChecklistTemplate, Long> {
    List<ChecklistTemplate> findAllByOrderByKindAscCodeAsc();
    List<ChecklistTemplate> findByKindAndIsActiveTrueOrderByIdAsc(ChecklistKind kind);
    Optional<ChecklistTemplate> findByCode(String code);
}
