package com.erp.api.modules.cm;

import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Component
public class NullCmSubledgerBridge implements CmSubledgerBridge {
    @Override public List<UnreconciledPayment> createdPayments(long bankAccountId) { return List.of(); }
    @Override public Optional<UnreconciledPayment> findPayment(long paymentId) { return Optional.empty(); }
    @Override public void markPaymentCleared(long paymentId, LocalDate clearedDate) {}
    @Override public void markPaymentUncleared(long paymentId) {}
    @Override public Map<Long, BigDecimal[]> unreconciledPaymentStats(Collection<Long> bankAccountIds, LocalDate asOf) { return Map.of(); }
    @Override public List<ConfirmedReceipt> confirmedReceipts(long bankAccountId, LocalDate from, LocalDate to) { return List.of(); }
    @Override public Optional<ConfirmedReceipt> findConfirmedReceipt(long receiptId) { return Optional.empty(); }
    @Override public Set<Long> receiptJournalIds() { return Set.of(); }
}
