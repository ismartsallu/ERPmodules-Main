package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApHoldRepository extends JpaRepository<ApHold, Long> {
    List<ApHold> findByInvoiceIdOrderByIdAsc(long invoiceId);
    List<ApHold> findByInvoiceIdAndStatus(long invoiceId, HoldStatus status);
    boolean existsByInvoiceIdAndStatus(long invoiceId, HoldStatus status);
}
