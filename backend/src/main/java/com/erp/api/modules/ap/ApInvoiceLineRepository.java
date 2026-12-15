package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ApInvoiceLineRepository extends JpaRepository<ApInvoiceLine, Long> {
    List<ApInvoiceLine> findByInvoiceIdOrderByLineNumberAsc(long invoiceId);
    List<ApInvoiceLine> findByInvoiceIdIn(Collection<Long> invoiceIds);
    List<ApInvoiceLine> findByPoDistributionIdIn(Collection<Long> poDistributionIds);
    List<ApInvoiceLine> findByReceivingTransactionIdIn(Collection<Long> txnIds);
    void deleteByInvoiceId(long invoiceId);
}
