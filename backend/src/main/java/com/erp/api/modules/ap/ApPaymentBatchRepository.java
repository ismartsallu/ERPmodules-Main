package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface ApPaymentBatchRepository extends JpaRepository<ApPaymentBatch, Long> {
    List<ApPaymentBatch> findByOperatingUnitIdInOrderByIdDesc(Collection<Long> ouIds);
    List<ApPaymentBatch> findByStatus(PaymentBatchStatus status);
}
