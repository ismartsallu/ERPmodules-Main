package com.erp.api.modules.hr;

import com.erp.api.modules.workflow.WorkflowEmployeeProvider;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@Primary
public class WorkflowEmployeeProviderImpl implements WorkflowEmployeeProvider {
    private final EmployeeRepository employees;

    public WorkflowEmployeeProviderImpl(EmployeeRepository employees) {
        this.employees = employees;
    }

    @Override
    public Optional<ChainNode> findActiveByUserId(long userId) {
        return employees.findByUserIdAndIsActiveTrue(userId).map(WorkflowEmployeeProviderImpl::node);
    }

    @Override
    public Optional<ChainNode> findById(long id) {
        return employees.findById(id).map(WorkflowEmployeeProviderImpl::node);
    }

    private static ChainNode node(Employee e) {
        return new ChainNode(e.getId(), e.getUserId(), e.getSupervisorId(), e.getJobTitle(), e.isActive());
    }
}
