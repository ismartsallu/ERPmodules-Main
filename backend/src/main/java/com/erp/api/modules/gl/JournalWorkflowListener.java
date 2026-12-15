package com.erp.api.modules.gl;

import com.erp.api.modules.workflow.WorkflowListener;
import org.springframework.stereotype.Component;

@Component
public class JournalWorkflowListener implements WorkflowListener {
    private final JournalRepository journals;

    public JournalWorkflowListener(JournalRepository journals) {
        this.journals = journals;
    }

    @Override
    public String documentType() {
        return JournalService.DOC_TYPE;
    }

    @Override
    public void onCompleted(long documentId, String outcome) {
        Journal j = journals.findById(documentId).orElse(null);
        if (j == null || j.getStatus() != JournalStatus.PendingApproval) return;
        j.setStatus(switch (outcome) {
            case "Approved" -> JournalStatus.Approved;
            case "Rejected" -> JournalStatus.Rejected;
            default -> JournalStatus.Draft;
        });
        journals.save(j);
    }
}
