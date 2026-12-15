package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ApBatchInvoiceRepository extends JpaRepository<ApBatchInvoice, Long> {
    List<ApBatchInvoice> findByBatchId(long batchId);
    Optional<ApBatchInvoice> findByBatchIdAndInvoiceId(long batchId, long invoiceId);
    int countByBatchId(long batchId);
    void deleteByBatchId(long batchId);
}
