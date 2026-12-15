package com.erp.api.modules.demo;

import com.erp.api.modules.gl.*;
import com.erp.api.modules.workflow.*;
import com.erp.api.shared.Notifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Component
public class ApprovalsDemoStep implements DemoStep {
    private final JournalService journalSvc;
    private final JournalRepository journalsRepo;
    private final BudgetTransferRepository transfersRepo;
    private final WorkflowService wf;
    private final WorkflowStepRepository wfSteps;
    private final Notifier notifier;

    public ApprovalsDemoStep(
            JournalService journalSvc,
            JournalRepository journalsRepo,
            BudgetTransferRepository transfersRepo,
            WorkflowService wf,
            WorkflowStepRepository wfSteps,
            Notifier notifier
    ) {
        this.journalSvc = journalSvc;
        this.journalsRepo = journalsRepo;
        this.transfersRepo = transfersRepo;
        this.wf = wf;
        this.wfSteps = wfSteps;
        this.notifier = notifier;
    }

    @Override
    public int order() {
        return 90;
    }

    @Override
    public void run(DemoContext c) {
        // Waiting for the CFO: Finance Manager already approved
        c.actAs(c.users.get("accountant@demo.local"));
        Journal racking = draft(c, c.d(10, 22), "Capitalise warehouse racking system", "PROJECTS",
                "140.14010", new BigDecimal("1250000"), "21010");
        WorkflowInstance i1 = submit(racking, new BigDecimal("1250000"));
        act(c, "finmgr@demo.local", i1.getId(), "approve", "Supported by supplier invoice and approved PO.");

        // Waiting for the Finance Manager
        c.actAs(c.users.get("accountant2@demo.local"));
        Journal insurance = draft(c, c.d(10, 23), "Prepaid insurance amortisation Q4", "ADJUSTMENT",
                "100.52070", new BigDecimal("380000"), "12020");
        submit(insurance, new BigDecimal("380000"));

        // Rejected by the CFO
        c.actAs(c.users.get("accountant@demo.local"));
        Journal provision = draft(c, c.d(10, 24), "Provision for doubtful debts - aged over 180 days", "ADJUSTMENT",
                "100.52110", new BigDecimal("900000"), "12090");
        WorkflowInstance i3 = submit(provision, new BigDecimal("900000"));
        act(c, "finmgr@demo.local", i3.getId(), "approve", "Ageing report attached.");
        act(c, "cfo@demo.local", i3.getId(), "reject", "Provision exceeds policy; re-assess against the latest ageing report.");

        // Fully approved, ready to post
        c.actAs(c.users.get("accountant@demo.local"));
        Journal bonus = draft(c, c.d(10, 25), "Q4 bonus accrual", "PAYROLL",
                "100.52010", new BigDecimal("450000"), "21020");
        WorkflowInstance i4 = submit(bonus, new BigDecimal("450000"));
        act(c, "finmgr@demo.local", i4.getId(), "approve", "Within approved bonus pool.");

        // Plain drafts
        c.actAs(c.users.get("accountant@demo.local"));
        draft(c, c.d(10, 26), "Staff training accrual", "ACCRUAL", "100.52070", new BigDecimal("45000"), "21020");
        draft(c, c.d(10, 27), "Reclass office renovation to fixed assets", "ADJUSTMENT", "100.14010", new BigDecimal("275000"), "100.52060");
        draft(c, c.d(10, 28), "Q4 marketing campaign provision", "ACCRUAL", "130.52050", new BigDecimal("320000"), "21020");

        // Budget transfer awaiting Finance Manager
        c.actAs(c.users.get("accountant@demo.local"));
        BudgetTransfer t = new BudgetTransfer();
        t.setLedgerId(c.ledgerId);
        t.setBudgetVersionId(c.budgetVersionId);
        t.setFromCodeCombinationId(c.acc("100.52070"));
        t.setToCodeCombinationId(c.acc("130.52080"));
        t.setPeriodId(c.periodByMonth.get(11));
        t.setAmount(new BigDecimal("12000"));
        t.setReason("Cover extra sales team travel for the Q4 exhibition");
        t.setStatus(BudgetTransferStatus.Pending);
        t = transfersRepo.save(t);
        wf.submit(BudgetTransferListener.DOC_TYPE, t.getId(), t.getAmount(), null, false, null);

        notifier.notifyUser(c.adminUserId, "Demo data loaded",
                "Al Noor Trading Co. (ANT) demo data is ready: journals JAN-OCT 2026, FY2026 budget, users and approvals.", "/");
        notifier.notifyUser(c.adminUserId, "Period NOV-2026 is open for future entry",
                "NOV-2026 and DEC-2026 accept entries but cannot be posted until opened.", "/gl/periods");
        notifier.notifyUser(c.adminUserId, "3 journals awaiting approval",
                "Warehouse racking (CFO), prepaid insurance (Finance Manager) and one approved journal ready to post.", "/workflow/inbox");
        notifier.notifyUser(c.adminUserId, "Budget transfer pending",
                "A SAR 12,000 transfer from Professional Fees to Travel is waiting for the Finance Manager.", "/workflow/inbox");
    }

    private Journal draft(DemoContext c, LocalDate d, String name, String cat, String drAcc, BigDecimal amt, String crAcc) {
        return journalSvc.create(new JournalService.JournalInput(
                c.ledgerId, name, null, JournalSources.MANUAL, cat,
                c.periodByMonth.get(d.getMonthValue()), d, "SAR", null, null, false,
                List.of(
                        new JournalService.JournalLineInput(c.acc(drAcc), amt, BigDecimal.ZERO),
                        new JournalService.JournalLineInput(c.acc(crAcc), BigDecimal.ZERO, amt)
                )
        ));
    }

    private WorkflowInstance submit(Journal j, BigDecimal amount) {
        j.setStatus(JournalStatus.PendingApproval);
        journalsRepo.save(j);
        return wf.submit(JournalService.DOC_TYPE, j.getId(), amount, null, false, null);
    }

    private void act(DemoContext c, String email, long instanceId, String action, String comment) {
        c.actAs(c.users.get(email));
        WorkflowStep step = wfSteps.findByInstanceIdOrderBySeqAsc(instanceId).stream()
                .filter(s -> s.getStatus() == StepStatus.Pending)
                .findFirst().orElseThrow();
        wf.act(step.getId(), action, comment, null);
    }
}
