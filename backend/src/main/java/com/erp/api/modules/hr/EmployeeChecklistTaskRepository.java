package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface EmployeeChecklistTaskRepository extends JpaRepository<EmployeeChecklistTask, Long> {
    List<EmployeeChecklistTask> findByChecklistIdOrderBySeqAsc(long checklistId);
    List<EmployeeChecklistTask> findByChecklistIdInOrderBySeqAsc(Collection<Long> checklistIds);
    boolean existsByChecklistIdAndStatus(long checklistId, ChecklistTaskStatus status);
    boolean existsByChecklistIdAndIdNotAndStatus(long checklistId, long id, ChecklistTaskStatus status);
}
