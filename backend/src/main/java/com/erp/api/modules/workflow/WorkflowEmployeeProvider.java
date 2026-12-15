package com.erp.api.modules.workflow;

import java.util.Optional;

public interface WorkflowEmployeeProvider {
    record ChainNode(long id, Long userId, Long supervisorId, String jobTitle, boolean isActive) {}

    Optional<ChainNode> findActiveByUserId(long userId);
    Optional<ChainNode> findById(long id);
}
