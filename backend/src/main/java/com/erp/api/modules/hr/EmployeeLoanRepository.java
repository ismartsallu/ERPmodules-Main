package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface EmployeeLoanRepository extends JpaRepository<EmployeeLoan, Long> {
    List<EmployeeLoan> findAllByOrderByIdDesc();
    List<EmployeeLoan> findByEmployeeIdAndStatus(long employeeId, LoanStatus status);
    List<EmployeeLoan> findByEmployeeIdOrderByIdAsc(long employeeId);
    List<EmployeeLoan> findByEmployeeIdInAndStatus(Collection<Long> empIds, LoanStatus status);
}
