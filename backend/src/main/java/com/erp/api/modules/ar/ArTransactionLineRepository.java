package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ArTransactionLineRepository extends JpaRepository<ArTransactionLine, Long> {
    List<ArTransactionLine> findByTransactionIdOrderByLineNumberAsc(long transactionId);
    void deleteByTransactionId(long transactionId);
}
