package com.erp.api.modules.hr;

import com.erp.api.modules.workflow.WorkflowListener;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SettlementWorkflowListener implements WorkflowListener {
    private final FinalSettlementRepository settlements;
    private final ObjectProvider<SettlementPosting> postingProvider;

    public SettlementWorkflowListener(
            FinalSettlementRepository settlements,
            ObjectProvider<SettlementPosting> postingProvider
    ) {
        this.settlements = settlements;
        this.postingProvider = postingProvider;
    }

    @Override
    public String documentType() {
        return HrRules.SETTLEMENT_DOC;
    }

    @Override
    @Transactional
    public void onCompleted(long documentId, String outcome) {
        FinalSettlement s = settlements.findById(documentId).orElse(null);
        if (s == null || s.getStatus() != SettlementStatus.Draft) return;
        if ("Approved".equals(outcome)) {
            postingProvider.getObject().approve(s);
        } else {
            s.setWorkflowInstanceId(null);
            settlements.save(s);
        }
    }
}
