package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PayrollResultRepository extends JpaRepository<PayrollResult, Long> {
    List<PayrollResult> findByRunId(long runId);
    List<PayrollResult> findByRunIdIn(List<Long> runIds);
    List<PayrollResult> findByEmployeeId(long employeeId);
    void deleteByRunId(long runId);
    long countByRunIdAndStatus(long runId, PayrollResultStatus status);
}
