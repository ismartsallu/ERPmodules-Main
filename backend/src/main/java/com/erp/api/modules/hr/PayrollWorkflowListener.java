package com.erp.api.modules.hr;

import com.erp.api.modules.workflow.WorkflowListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class PayrollWorkflowListener implements WorkflowListener {
    private final PayrollRunRepository runs;

    public PayrollWorkflowListener(PayrollRunRepository runs) {
        this.runs = runs;
    }

    @Override
    public String documentType() {
        return HrRules.RUN_DOC;
    }

    @Override
    @Transactional
    public void onCompleted(long documentId, String outcome) {
        PayrollRun run = runs.findById(documentId).orElse(null);
        if (run == null || run.getStatus() != PayrollRunStatus.Calculated) return;
        if ("Approved".equals(outcome)) {
            run.setStatus(PayrollRunStatus.Approved);
            run.setApprovedAt(Instant.now());
            runs.saveAndFlush(run);
        }
    }
}
