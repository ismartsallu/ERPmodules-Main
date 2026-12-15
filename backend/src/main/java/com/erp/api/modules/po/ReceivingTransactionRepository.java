package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ReceivingTransactionRepository extends JpaRepository<ReceivingTransaction, Long> {
    List<ReceivingTransaction> findByReceiptIdOrderByIdAsc(long receiptId);
    List<ReceivingTransaction> findByParentIdOrderByIdAsc(long parentId);
    List<ReceivingTransaction> findByPoLineIdOrderByIdAsc(long poLineId);
    List<ReceivingTransaction> findByPoLineIdInOrderByIdAsc(Collection<Long> poLineIds);
}
