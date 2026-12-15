package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    Optional<Employee> findByEmployeeNumber(String employeeNumber);
    Optional<Employee> findByUserId(long userId);
    Optional<Employee> findByUserIdAndIsActiveTrue(long userId);
    List<Employee> findByIsActiveTrueOrderByEmployeeNumberAsc();
    List<Employee> findAllByOrderByEmployeeNumberAsc();
    boolean existsByDepartmentIdAndStatusNot(long departmentId, EmployeeStatus status);
}
