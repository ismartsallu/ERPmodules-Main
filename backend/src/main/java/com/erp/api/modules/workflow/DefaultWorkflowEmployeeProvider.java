package com.erp.api.modules.workflow;

import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class DefaultWorkflowEmployeeProvider implements WorkflowEmployeeProvider {
    @Override
    public Optional<ChainNode> findActiveByUserId(long userId) {
        return Optional.empty();
    }

    @Override
    public Optional<ChainNode> findById(long id) {
        return Optional.empty();
    }
}
