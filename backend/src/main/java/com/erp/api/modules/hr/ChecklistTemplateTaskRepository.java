package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ChecklistTemplateTaskRepository extends JpaRepository<ChecklistTemplateTask, Long> {
    List<ChecklistTemplateTask> findByTemplateIdOrderBySeqAsc(long templateId);
    int countByTemplateId(long templateId);
    void deleteByTemplateId(long templateId);
}
