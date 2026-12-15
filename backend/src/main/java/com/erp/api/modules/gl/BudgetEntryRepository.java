package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetEntryRepository extends JpaRepository<BudgetEntry, Long> {
    boolean existsByVersionId(long versionId);
}
