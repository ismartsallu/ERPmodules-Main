package com.erp.api.modules.demo;

import com.erp.api.modules.ap.*;
import com.erp.api.modules.cm.*;
import com.erp.api.modules.gl.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Component
public class CashStatementDemoStep implements DemoStep {
    private final CmService cmSvc;
    private final ReconciliationService recSvc;
    private final BankAccountRepository bankAcctsRepo;
    private final ApPaymentRepository paymentsRepo;
    private final JournalRepository journalsRepo;
    private final JournalLineRepository jLinesRepo;

    public CashStatementDemoStep(
            CmService cmSvc,
            ReconciliationService recSvc,
            BankAccountRepository bankAcctsRepo,
            ApPaymentRepository paymentsRepo,
            JournalRepository journalsRepo,
            JournalLineRepository jLinesRepo
    ) {
        this.cmSvc = cmSvc;
        this.recSvc = recSvc;
        this.bankAcctsRepo = bankAcctsRepo;
        this.paymentsRepo = paymentsRepo;
        this.journalsRepo = journalsRepo;
        this.jLinesRepo = jLinesRepo;
    }

    @Override
    public int order() {
        return 190;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        BankAccount acct = bankAcctsRepo.findByLegalEntityIdOrderByNameAsc(c.legalEntityId).stream()
                .filter(a -> "ANT Al Rajhi SAR".equals(a.getName()))
                .findFirst().orElse(null);
        if (acct == null) return;

        LocalDate from = c.d(8, 25);
        LocalDate to = c.d(9, 30);

        List<StatementFileHelper.StatementLineInput> lines = new ArrayList<>();
        paymentsRepo.findByBankAccountId(acct.getId()).stream()
                .filter(p -> p.getStatus() == ApPaymentDocStatus.Created
                        && !p.getPaymentDate().isBefore(from) && p.getPaymentDate().isBefore(to))
                .sorted(Comparator.comparing(ApPayment::getPaymentDate).thenComparingLong(ApPayment::getId))
                .forEach(p -> lines.add(new StatementFileHelper.StatementLineInput(
                        p.getPaymentDate().plusDays(1),
                        p.getAmount().negate(),
                        "SARIE transfer " + p.getNumber(),
                        p.getChequeNumber() != null ? p.getChequeNumber() : p.getNumber()
                )));

        List<Journal> posted = journalsRepo.findAll().stream()
                .filter(j -> j.getStatus() == JournalStatus.Posted)
                .toList();
        List<Long> jIds = posted.stream().map(Journal::getId).toList();
        Map<Long, BigDecimal> netByJ = new HashMap<>();
        if (!jIds.isEmpty()) {
            for (JournalLine jl : jLinesRepo.findByJournalIdIn(jIds)) {
                if (jl.getCodeCombinationId() == acct.getCashAccountId()) {
                    netByJ.merge(jl.getJournalId(), jl.getAccountedDr().subtract(jl.getAccountedCr()), BigDecimal::add);
                }
            }
        }

        BigDecimal opening = BigDecimal.ZERO;
        List<Journal> inWindow = new ArrayList<>();
        for (Journal j : posted) {
            BigDecimal net = netByJ.get(j.getId());
            if (net == null || net.compareTo(BigDecimal.ZERO) == 0) continue;
            if (j.getAccountingDate().isBefore(from)) {
                opening = opening.add(net);
            } else if (!j.getAccountingDate().isAfter(to) && !"AP".equals(j.getSourceModule())) {
                inWindow.add(j);
            }
        }
        inWindow.sort(Comparator.comparing(Journal::getAccountingDate).thenComparingLong(Journal::getId));
        for (Journal j : inWindow) {
            lines.add(new StatementFileHelper.StatementLineInput(
                    j.getAccountingDate(), netByJ.get(j.getId()), j.getName(), j.getNumber()
            ));
        }

        lines.add(new StatementFileHelper.StatementLineInput(to, new BigDecimal("-185.00"), "Monthly account fee and transfer charges", "FEE-SEP-2026"));

        CmService.StatementSaved saved = cmSvc.saveStatement(acct.getId(), "RJHI-SEP-2026", to, opening, null, lines);
        BankStatementLine feeLine = saved.lines().get(saved.lines().size() - 1);
        recSvc.external(feeLine.getId(), c.acc("52090"), "Bank charges: September account fee");
        recSvc.autoReconcile(saved.statement().getId());
    }
}
