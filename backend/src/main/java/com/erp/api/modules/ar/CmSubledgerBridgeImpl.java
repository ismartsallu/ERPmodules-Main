package com.erp.api.modules.ar;

import com.erp.api.modules.ap.ApPayment;
import com.erp.api.modules.ap.ApPaymentDocStatus;
import com.erp.api.modules.ap.ApPaymentRepository;
import com.erp.api.modules.ap.PaymentService;
import com.erp.api.modules.cm.CmSubledgerBridge;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
@Primary
public class CmSubledgerBridgeImpl implements CmSubledgerBridge {
    private final ApPaymentRepository apPayments;
    private final PaymentService apPaySvc;
    private final ArReceiptRepository arReceipts;

    public CmSubledgerBridgeImpl(
            ApPaymentRepository apPayments,
            PaymentService apPaySvc,
            ArReceiptRepository arReceipts
    ) {
        this.apPayments = apPayments;
        this.apPaySvc = apPaySvc;
        this.arReceipts = arReceipts;
    }

    @Override
    public List<UnreconciledPayment> createdPayments(long bankAccountId) {
        return apPayments.findByBankAccountId(bankAccountId).stream()
                .filter(p -> p.getStatus() == ApPaymentDocStatus.Created)
                .map(CmSubledgerBridgeImpl::toPayment)
                .toList();
    }

    @Override
    public Optional<UnreconciledPayment> findPayment(long paymentId) {
        return apPayments.findById(paymentId).map(CmSubledgerBridgeImpl::toPayment);
    }

    @Override
    public void markPaymentCleared(long paymentId, LocalDate clearedDate) {
        apPaySvc.markCleared(paymentId, clearedDate);
    }

    @Override
    public void markPaymentUncleared(long paymentId) {
        apPaySvc.markUncleared(paymentId);
    }

    @Override
    public Map<Long, BigDecimal[]> unreconciledPaymentStats(Collection<Long> bankAccountIds, LocalDate asOf) {
        if (bankAccountIds == null || bankAccountIds.isEmpty()) return Map.of();
        Map<Long, Integer> counts = new HashMap<>();
        Map<Long, BigDecimal> sums = new HashMap<>();
        for (ApPayment p : apPayments.findByBankAccountIdInAndStatus(bankAccountIds, ApPaymentDocStatus.Created)) {
            if (!p.getPaymentDate().isAfter(asOf)) {
                counts.merge(p.getBankAccountId(), 1, Integer::sum);
                sums.merge(p.getBankAccountId(), p.getAmount(), BigDecimal::add);
            }
        }
        Map<Long, BigDecimal[]> out = new HashMap<>();
        for (Long bid : counts.keySet()) {
            out.put(bid, new BigDecimal[]{BigDecimal.valueOf(counts.get(bid)), sums.get(bid)});
        }
        return out;
    }

    @Override
    public List<ConfirmedReceipt> confirmedReceipts(long bankAccountId, LocalDate from, LocalDate to) {
        return arReceipts.findByBankAccountIdAndStatusAndReceiptDateBetween(
                bankAccountId, ArReceiptStatus.Confirmed, from, to
        ).stream().map(CmSubledgerBridgeImpl::toReceipt).toList();
    }

    @Override
    public Optional<ConfirmedReceipt> findConfirmedReceipt(long receiptId) {
        return arReceipts.findById(receiptId)
                .filter(r -> r.getStatus() == ArReceiptStatus.Confirmed)
                .map(CmSubledgerBridgeImpl::toReceipt);
    }

    @Override
    public Set<Long> receiptJournalIds() {
        Set<Long> ids = new HashSet<>();
        for (ArReceipt r : arReceipts.findAll()) {
            if (r.getGlJournalId() != null) ids.add(r.getGlJournalId());
        }
        return ids;
    }

    private static UnreconciledPayment toPayment(ApPayment p) {
        return new UnreconciledPayment(
                p.getId(), p.getNumber(), p.getBankAccountId(), p.getPaymentDate(),
                p.getAmount(), p.getChequeNumber(), p.getMethod().name(),
                p.getStatus() == ApPaymentDocStatus.Cleared
        );
    }

    private static ConfirmedReceipt toReceipt(ArReceipt r) {
        return new ConfirmedReceipt(
                r.getId(), r.getNumber(), r.getBankAccountId(), r.getReceiptDate(),
                r.getAmount(), r.getReference(), r.getMethod().name()
        );
    }
}
