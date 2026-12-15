package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApPrepaymentApplicationRepository extends JpaRepository<ApPrepaymentApplication, Long> {
    List<ApPrepaymentApplication> findByInvoiceIdOrPrepaymentIdOrderByIdAsc(long invoiceId, long prepaymentId);
    List<ApPrepaymentApplication> findByInvoiceId(long invoiceId);
}
