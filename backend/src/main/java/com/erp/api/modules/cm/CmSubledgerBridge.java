package com.erp.api.modules.cm;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public interface CmSubledgerBridge {
    record UnreconciledPayment(long id, String number, long bankAccountId, LocalDate paymentDate,
                                      BigDecimal amount, String chequeNumber, String method, boolean cleared) {}
    record ConfirmedReceipt(long id, String number, long bankAccountId, LocalDate receiptDate,
                                   BigDecimal amount, String reference, String method) {}

    List<UnreconciledPayment> createdPayments(long bankAccountId);
    Optional<UnreconciledPayment> findPayment(long paymentId);
    void markPaymentCleared(long paymentId, LocalDate clearedDate);
    void markPaymentUncleared(long paymentId);
    Map<Long, BigDecimal[]> unreconciledPaymentStats(Collection<Long> bankAccountIds, LocalDate asOf);

    List<ConfirmedReceipt> confirmedReceipts(long bankAccountId, LocalDate from, LocalDate to);
    Optional<ConfirmedReceipt> findConfirmedReceipt(long receiptId);
    Set<Long> receiptJournalIds();
}
