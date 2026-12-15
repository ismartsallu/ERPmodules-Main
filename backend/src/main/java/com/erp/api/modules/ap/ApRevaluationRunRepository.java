package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApRevaluationRunRepository extends JpaRepository<ApRevaluationRun, Long> {
    List<ApRevaluationRun> findByLedgerIdOrderByIdDesc(long ledgerId);
    List<ApRevaluationRun> findByLedgerIdAndPeriodId(long ledgerId, long periodId);
}
