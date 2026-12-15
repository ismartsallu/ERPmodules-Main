package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PayrollRunRepository extends JpaRepository<PayrollRun, Long> {
    List<PayrollRun> findAllByOrderByIdDesc();
    List<PayrollRun> findByPeriodIdInAndStatusNot(Collection<Long> periodIds, PayrollRunStatus status);
    List<PayrollRun> findByPeriodIdAndKindAndStatusNot(long periodId, PayrollRunKind kind, PayrollRunStatus status);
    List<PayrollRun> findByStatus(PayrollRunStatus status);
    Optional<PayrollRun> findByNumber(String number);
}
