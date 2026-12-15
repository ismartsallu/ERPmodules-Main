package com.erp.api.modules.gl;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface BudgetControlRepository extends JpaRepository<BudgetControl, Long> {
    List<BudgetControl> findByLedgerId(long ledgerId);
    boolean existsByBudgetVersionId(long versionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM BudgetControl c WHERE c.id IN :ids ORDER BY c.id ASC")
    List<BudgetControl> findLockedByIdInOrderByIdAsc(List<Long> ids);
}
