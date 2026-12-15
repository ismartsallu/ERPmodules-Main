package com.erp.api.modules.zatca;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ZatcaDocumentRepository extends JpaRepository<ZatcaDocument, Long> {
    boolean existsByTransactionId(long transactionId);
    Optional<ZatcaDocument> findByTransactionId(long transactionId);
    long countByKindAndStatusInAndCreatedAtBefore(ZatcaInvoiceKind kind, List<ZatcaDocumentStatus> statuses, Instant cutoff);
    List<ZatcaDocument> findAllByOrderByIdDesc();
}
