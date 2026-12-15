package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ApInvoicePaymentRepository extends JpaRepository<ApInvoicePayment, Long> {
    List<ApInvoicePayment> findByPaymentIdOrderByIdAsc(long paymentId);
    List<ApInvoicePayment> findByPaymentIdIn(Collection<Long> paymentIds);
    List<ApInvoicePayment> findByInvoiceIdOrderByIdAsc(long invoiceId);
}
