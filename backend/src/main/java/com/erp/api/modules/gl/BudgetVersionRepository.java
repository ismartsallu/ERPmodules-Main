package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BudgetVersionRepository extends JpaRepository<BudgetVersion, Long> {
    List<BudgetVersion> findByLedgerIdAndFiscalYearAndIsCurrentTrue(long ledgerId, int fiscalYear);
    List<BudgetVersion> findAllByOrderByFiscalYearDescNameAsc();
}
