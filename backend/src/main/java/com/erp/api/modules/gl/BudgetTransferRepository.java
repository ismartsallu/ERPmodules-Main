package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BudgetTransferRepository extends JpaRepository<BudgetTransfer, Long> {
    boolean existsByBudgetVersionId(long versionId);
    List<BudgetTransfer> findAllByOrderByIdDesc();
}
