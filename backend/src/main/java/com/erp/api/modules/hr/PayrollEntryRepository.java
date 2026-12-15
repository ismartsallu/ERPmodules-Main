package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface PayrollEntryRepository extends JpaRepository<PayrollEntry, Long> {
    List<PayrollEntry> findAllByOrderByIdDesc();
    List<PayrollEntry> findByPeriodIdAndStatusAndPayrollRunIdIsNullAndEmployeeIdIn(long periodId, PayrollEntryStatus status, Collection<Long> empIds);
    List<PayrollEntry> findByPayrollRunId(long runId);
    List<PayrollEntry> findByLoanIdAndPayrollRunIdIsNotNull(long loanId);
}
