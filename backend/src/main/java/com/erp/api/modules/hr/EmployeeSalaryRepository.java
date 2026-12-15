package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface EmployeeSalaryRepository extends JpaRepository<EmployeeSalary, Long> {
    List<EmployeeSalary> findByEmployeeId(long employeeId);
    List<EmployeeSalary> findByEmployeeIdIn(Collection<Long> employeeIds);
    List<EmployeeSalary> findByEmployeeIdAndComponentIdIn(long employeeId, Collection<Long> componentIds);
}
