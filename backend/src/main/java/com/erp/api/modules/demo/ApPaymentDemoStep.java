package com.erp.api.modules.demo;

import com.erp.api.modules.ap.*;
import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

@Component
public class ApPaymentDemoStep implements DemoStep {
    private final PaymentService svc;
    private final ApInvoiceRepository invoicesRepo;
    private final ApBatchInvoiceRepository batchInvRepo;
    private final BankAccountRepository bankAcctsRepo;

    public ApPaymentDemoStep(
            PaymentService svc,
            ApInvoiceRepository invoicesRepo,
            ApBatchInvoiceRepository batchInvRepo,
            BankAccountRepository bankAcctsRepo
    ) {
        this.svc = svc;
        this.invoicesRepo = invoicesRepo;
        this.batchInvRepo = batchInvRepo;
        this.bankAcctsRepo = bankAcctsRepo;
    }

    @Override
    public int order() {
        return 180;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        List<Long> ous = new ArrayList<>(c.operatingUnits.values());
        List<ApInvoice> allInv = invoicesRepo.findByOperatingUnitIdInAndStatus(ous, ApInvoiceStatus.Validated);
        if (allInv.isEmpty()) return;

        BankAccount bank = bankAcctsRepo.findByLegalEntityIdAndIsActiveTrueOrderByNameAsc(c.legalEntityId).stream()
                .filter(b -> "SAR".equals(b.getCurrency()))
                .sorted(Comparator
                        .comparing((BankAccount b) -> b.getName().contains("Rajhi")).reversed()
                        .thenComparingLong(BankAccount::getId))
                .findFirst().orElse(null);
        if (bank == null) return;

        for (ApInvoice pre : allInv) {
            if (pre.getType() != ApInvoiceType.Prepayment || pre.getPaymentStatus() != ApPaymentStatus.Unpaid) continue;
            LocalDate d = c.d(10, 1);
            if (d.isBefore(pre.getGlDate())) d = pre.getGlDate();
            else if (d.isAfter(pre.getGlDate().plusDays(5))) d = pre.getGlDate().plusDays(5);
            LocalDate payDate = d;
            tryStep(() -> svc.create(new PaymentService.PaymentInput(
                    bank.getId(), pre.getSupplierId(), pre.getSupplierSiteId(),
                    PaymentMethod.BankTransfer, payDate,
                    List.of(new PaymentService.PayInvoicePick(pre.getId(), null))
            )));
        }

        List<Long> released = new ArrayList<>();
        LocalDate[][] windows = {
                {c.d(8, 28), c.d(8, 28)},
                {c.d(9, 28), c.d(9, 28)},
                {c.d(10, 12), c.d(10, 10)}
        };
        for (LocalDate[] win : windows) {
            for (long ou : ous) {
                tryStep(() -> {
                    long batchId = svc.createBatch(new PaymentService.BatchInput(
                            ou, bank.getId(), PaymentMethod.BankTransfer, win[0], win[1], null
                    ));
                    List<Long> ids = batchInvRepo.findByBatchId(batchId).stream()
                            .map(ApBatchInvoice::getInvoiceId).sorted().toList();
                    for (int k = 3; k < ids.size(); k += 4) {
                        svc.removeInvoice(batchId, ids.get(k));
                        released.add(ids.get(k));
                    }
                    svc.confirmBatch(batchId);
                });
            }
        }

        int count = 0;
        for (long id : released) {
            if (count >= 2) break;
            tryStep(() -> {
                ApInvoice i = invoicesRepo.findById(id).orElse(null);
                if (i != null && i.getStatus() == ApInvoiceStatus.Validated
                        && i.getPaymentStatus() == ApPaymentStatus.Unpaid
                        && i.getType() == ApInvoiceType.Standard) {
                    svc.create(new PaymentService.PaymentInput(
                            bank.getId(), i.getSupplierId(), i.getSupplierSiteId(),
                            PaymentMethod.Cheque, c.d(10, 20),
                            List.of(new PaymentService.PayInvoicePick(id, null))
                    ));
                }
            });
            count++;
        }
    }

    private static void tryStep(Runnable step) {
        try {
            step.run();
        } catch (DomainException ignored) {
        }
    }
}
