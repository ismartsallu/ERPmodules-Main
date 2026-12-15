package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ArAdjustmentRepository extends JpaRepository<ArAdjustment, Long> {
    List<ArAdjustment> findAllByOrderByIdDesc();
    List<ArAdjustment> findByTransactionIdInAndStatus(List<Long> txnIds, ArAdjustmentStatus status);
}
