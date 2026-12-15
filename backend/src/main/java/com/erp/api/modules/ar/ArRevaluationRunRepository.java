package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ArRevaluationRunRepository extends JpaRepository<ArRevaluationRun, Long> {
    List<ArRevaluationRun> findByLedgerIdOrderByIdDesc(long ledgerId);
    Optional<ArRevaluationRun> findByLedgerIdAndPeriodId(long ledgerId, long periodId);
}
