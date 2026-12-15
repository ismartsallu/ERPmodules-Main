package com.erp.api.modules.ar;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Component
public class ArReceiptDemoStep implements DemoStep {
    private final ReceiptsService receipts;
    private final ApplicationsService apps;
    private final ArTransactionRepository txns;
    private final BankAccountRepository bankAccts;

    public ArReceiptDemoStep(
            ReceiptsService receipts,
            ApplicationsService apps,
            ArTransactionRepository txns,
            BankAccountRepository bankAccts
    ) {
        this.receipts = receipts;
        this.apps = apps;
        this.txns = txns;
        this.bankAccts = bankAccts;
    }

    @Override
    public int order() {
        return 240;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        BankAccount bank = bankAccts.findByLegalEntityIdAndIsActiveTrueOrderByNameAsc(c.legalEntityId).stream()
                .filter(b -> "SAR".equals(b.getCurrency()))
                .findFirst().orElse(null);
        if (bank == null) return;

        List<ArTransaction> open = txns.findByOperatingUnitIdInAndStatus(
                        c.operatingUnits.values(), ArTransactionStatus.Complete).stream()
                .filter(t -> t.getTxnClass() == ArTransactionClass.Invoice
                        && "SAR".equals(t.getCurrency())
                        && t.getAmountDue().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Comparator.comparing(ArTransaction::getTransactionDate).thenComparingLong(ArTransaction::getId))
                .toList();
        if (open.isEmpty()) return;

        // 1. Full settlement of the oldest SAR invoice
        ArTransaction inv0 = open.get(0);
        LocalDate d0 = safeReceiptDate(inv0.getGlDate().plusDays(12), c.d(10, 20));
        createAndApply(inv0.getOperatingUnitId(), inv0.getCustomerId(), inv0.getBillToSiteId(), bank.getId(),
                ArReceiptMethod.BankTransfer, d0, inv0.getAmountDue(), "SARIE-AR-001", "Full settlement",
                List.of(new ApplicationsService.ApplyLine(inv0.getId(), inv0.getAmountDue())), BigDecimal.ZERO);

        // 2. Partial payment on second SAR invoice (leaves balance overdue for dunning/collection)
        if (open.size() > 1) {
            ArTransaction inv1 = open.get(1);
            BigDecimal half = inv1.getAmountDue().multiply(new BigDecimal("0.50")).setScale(2, RoundingMode.HALF_UP);
            if (half.compareTo(BigDecimal.ZERO) > 0) {
                LocalDate d1 = safeReceiptDate(inv1.getGlDate().plusDays(14), c.d(10, 22));
                createAndApply(inv1.getOperatingUnitId(), inv1.getCustomerId(), inv1.getBillToSiteId(), bank.getId(),
                        ArReceiptMethod.BankTransfer, d1, half, "SARIE-AR-002", "Partial installment payment",
                        List.of(new ApplicationsService.ApplyLine(inv1.getId(), half)), BigDecimal.ZERO);
            }
        }

        // 3. Receipt with extra On-Account credit left unapplied
        if (open.size() > 2) {
            ArTransaction inv2 = open.get(2);
            BigDecimal applyAmt = inv2.getAmountDue().multiply(new BigDecimal("0.40")).setScale(2, RoundingMode.HALF_UP);
            BigDecimal onAcct = new BigDecimal("1500.00");
            LocalDate d2 = safeReceiptDate(inv2.getGlDate().plusDays(10), c.d(10, 24));
            createAndApply(inv2.getOperatingUnitId(), inv2.getCustomerId(), inv2.getBillToSiteId(), bank.getId(),
                    ArReceiptMethod.Cheque, d2, applyAmt.add(onAcct), "CHQ-88412", "Payment plus advance retainer",
                    List.of(new ApplicationsService.ApplyLine(inv2.getId(), applyAmt)), onAcct);
        }
    }

    private void createAndApply(
            long ouId, long custId, long siteId, long bankId, ArReceiptMethod method,
            LocalDate date, BigDecimal totalAmt, String ref, String comments,
            List<ApplicationsService.ApplyLine> lines, BigDecimal onAccount
    ) {
        try {
            long rid = receipts.create(new ReceiptsService.ReceiptInput(
                    ouId, custId, siteId, bankId, method, date, date, totalAmt, ref, comments
            ));
            apps.apply(rid, new ApplicationsService.ApplyInput(lines, onAccount, false, date));
        } catch (DomainException ignored) {
        }
    }

    private static LocalDate safeReceiptDate(LocalDate d, LocalDate max) {
        return d.isAfter(max) ? max : d;
    }
}
