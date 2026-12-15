package com.erp.api.modules.workflow;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkflowStepRepository extends JpaRepository<WorkflowStep, Long> {
    List<WorkflowStep> findByInstanceIdOrderBySeqAsc(long instanceId);
    List<WorkflowStep> findByInstanceIdInOrderBySeqAsc(List<Long> instanceIds);
    void deleteByInstanceId(long instanceId);
}
