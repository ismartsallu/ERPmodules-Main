package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EmployeeBankAccountRepository extends JpaRepository<EmployeeBankAccount, Long> {
    List<EmployeeBankAccount> findByEmployeeIdOrderByIsActiveDescIsPrimaryDescIdAsc(long employeeId);
    List<EmployeeBankAccount> findByEmployeeIdAndIsActiveTrue(long employeeId);
    List<EmployeeBankAccount> findByEmployeeIdInAndIsActiveTrue(Collection<Long> employeeIds);
    Optional<EmployeeBankAccount> findByIdAndEmployeeId(long id, long employeeId);
    boolean existsByIsActiveTrueAndIbanHashAndEmployeeIdNot(String ibanHash, long employeeId);
}
