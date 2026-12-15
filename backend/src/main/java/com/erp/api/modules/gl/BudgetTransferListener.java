package com.erp.api.modules.gl;

import com.erp.api.modules.org.AccountingPeriod;
import com.erp.api.modules.org.AccountingPeriodRepository;
import com.erp.api.modules.workflow.WorkflowListener;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class BudgetTransferListener implements WorkflowListener {
    public static final String DOC_TYPE = "GL_BUDGET_TRANSFER";

    private final BudgetTransferRepository transfers;
    private final AccountingPeriodRepository periods;
    private final BudgetEntryService entries;
    private final FundsCheckService funds;

    public BudgetTransferListener(
            BudgetTransferRepository transfers,
            AccountingPeriodRepository periods,
            BudgetEntryService entries,
            FundsCheckService funds
    ) {
        this.transfers = transfers;
        this.periods = periods;
        this.entries = entries;
        this.funds = funds;
    }

    @Override
    public String documentType() {
        return DOC_TYPE;
    }

    @Override
    public void onCompleted(long documentId, String outcome) {
        BudgetTransfer t = transfers.findById(documentId).orElse(null);
        if (t == null || t.getStatus() != BudgetTransferStatus.Pending) return;
        if (!"Approved".equals(outcome)) {
            t.setStatus("Rejected".equals(outcome) ? BudgetTransferStatus.Rejected : BudgetTransferStatus.Draft);
            transfers.save(t);
            return;
        }
        AccountingPeriod p = periods.findById(t.getPeriodId()).orElseThrow();
        FundsCheckService.Triple tri = funds.amounts(t.getLedgerId(), t.getBudgetVersionId(), t.getFromCodeCombinationId(), p, BudgetTimeBasis.Period);
        BigDecimal available = tri.budget().subtract(tri.encumbrance()).subtract(tri.actual());
        try {
            if (available.compareTo(t.getAmount()) < 0) {
                throw new DomainException(String.format("Source has only %,.2f available.", available));
            }
            entries.addEntries(t.getBudgetVersionId(), List.of(
                    new BudgetEntryService.EntryItem(t.getFromCodeCombinationId(), t.getPeriodId(), t.getAmount().negate(), "Transfer #" + t.getId() + " out"),
                    new BudgetEntryService.EntryItem(t.getToCodeCombinationId(), t.getPeriodId(), t.getAmount(), "Transfer #" + t.getId() + " in")
            ));
            t.setStatus(BudgetTransferStatus.Approved);
        } catch (DomainException ex) {
            t.setStatus(BudgetTransferStatus.Rejected);
            t.setOutcome("Not applied: " + ex.getMessage());
        }
        transfers.save(t);
    }
}
