package com.erp.api.modules.ap;

import com.erp.api.modules.workflow.WorkflowListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ApInvoiceWorkflowListener implements WorkflowListener {
    private final ApInvoiceRepository invoices;

    public ApInvoiceWorkflowListener(ApInvoiceRepository invoices) {
        this.invoices = invoices;
    }

    @Override
    public String documentType() {
        return ApRules.DOC_TYPE;
    }

    @Override
    @Transactional
    public void onCompleted(long documentId, String outcome) {
        ApInvoice inv = invoices.findById(documentId).orElse(null);
        if (inv == null || inv.getApprovalStatus() != ApApprovalStatus.Pending) return;
        inv.setApprovalStatus("Approved".equals(outcome) ? ApApprovalStatus.Approved : ApApprovalStatus.Rejected);
        invoices.save(inv);
    }
}
