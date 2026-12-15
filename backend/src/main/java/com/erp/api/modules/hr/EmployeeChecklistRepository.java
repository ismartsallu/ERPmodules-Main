package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeeChecklistRepository extends JpaRepository<EmployeeChecklist, Long> {
    List<EmployeeChecklist> findByEmployeeIdOrderByIdDesc(long employeeId);
    List<EmployeeChecklist> findByStatusOrderByIdDesc(ChecklistStatus status);
    Optional<EmployeeChecklist> findByEmployeeIdAndKindAndStatus(long employeeId, ChecklistKind kind, ChecklistStatus status);
    boolean existsByTemplateId(long templateId);
}
