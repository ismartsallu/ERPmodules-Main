package com.erp.api.modules.ar;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ArTransactionRepository extends JpaRepository<ArTransaction, Long> {
    Optional<ArTransaction> findByNumber(String number);
    List<ArTransaction> findByCustomerIdAndStatusAndOperatingUnitIdIn(long customerId, ArTransactionStatus status, Collection<Long> ouIds);
    List<ArTransaction> findByOperatingUnitIdInAndStatus(Collection<Long> ouIds, ArTransactionStatus status);
    List<ArTransaction> findByReferenceTransactionIdAndTxnClassAndStatusAndIdNot(long refId, ArTransactionClass cls, ArTransactionStatus status, long selfId);
    List<ArTransaction> findByReferenceTransactionIdAndTxnClassAndStatus(long refId, ArTransactionClass cls, ArTransactionStatus status);
    List<ArTransaction> findBySourceAndSourceIdOrderByTransactionDateDesc(String source, long sourceId);
    List<ArTransaction> findBySourceAndSourceIdOrderByIdAsc(String source, long sourceId);
    boolean existsBySourceAndSourceIdAndTransactionDateAndStatusNot(String source, long sourceId, LocalDate txnDate, ArTransactionStatus status);
    List<ArTransaction> findByLedgerIdAndStatusAndGlDateLessThanEqual(long ledgerId, ArTransactionStatus status, LocalDate end);
    List<ArTransaction> findByLedgerIdAndStatusAndGlDateBetween(long ledgerId, ArTransactionStatus status, LocalDate start, LocalDate end);
    List<ArTransaction> findByIdIn(Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ArTransaction t WHERE t.id = :id")
    Optional<ArTransaction> lockById(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ArTransaction t WHERE t.id IN :ids ORDER BY t.id ASC")
    List<ArTransaction> lockByIdIn(@Param("ids") Collection<Long> ids);
}
