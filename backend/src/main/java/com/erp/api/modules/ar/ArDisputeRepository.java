package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ArDisputeRepository extends JpaRepository<ArDispute, Long> {
    List<ArDispute> findByTransactionIdAndStatus(long transactionId, ArDisputeStatus status);
    List<ArDispute> findByStatus(ArDisputeStatus status);
    List<ArDispute> findAllByOrderByIdDesc();
}
