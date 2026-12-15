package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface EmployeeDocumentRepository extends JpaRepository<EmployeeDocument, Long> {
    List<EmployeeDocument> findByEmployeeId(long employeeId);
    List<EmployeeDocument> findByExpiryDateIsNotNullAndExpiryDateLessThanEqualOrderByExpiryDateAsc(LocalDate limit);
}
