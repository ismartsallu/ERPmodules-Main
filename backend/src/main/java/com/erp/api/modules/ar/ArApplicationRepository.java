package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ArApplicationRepository extends JpaRepository<ArApplication, Long> {
    List<ArApplication> findByReceiptIdOrderByIdAsc(long receiptId);
    List<ArApplication> findByReceiptIdAndStatusOrderByIdAsc(long receiptId, ArApplicationStatus status);
    List<ArApplication> findByReceiptIdInAndKindAndStatus(Collection<Long> receiptIds, ArApplicationKind kind, ArApplicationStatus status);
    Optional<ArApplication> findByIdAndReceiptId(long id, long receiptId);
    List<ArApplication> findByStatusAndKindAndReceiptIdIsNotNull(ArApplicationStatus status, ArApplicationKind kind);
}
