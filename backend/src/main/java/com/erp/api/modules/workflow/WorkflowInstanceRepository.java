package com.erp.api.modules.workflow;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkflowInstanceRepository extends JpaRepository<WorkflowInstance, Long> {
    boolean existsByDocumentTypeAndDocumentIdAndStatus(String documentType, long documentId, InstanceStatus status);
    List<WorkflowInstance> findByDocumentTypeAndDocumentIdOrderByIdDesc(String documentType, long documentId);
    List<WorkflowInstance> findByStatus(InstanceStatus status);
}
