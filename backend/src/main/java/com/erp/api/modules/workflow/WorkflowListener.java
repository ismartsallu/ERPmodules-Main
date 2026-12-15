package com.erp.api.modules.workflow;

public interface WorkflowListener {
    String documentType();
    void onCompleted(long documentId, String outcome);
}
