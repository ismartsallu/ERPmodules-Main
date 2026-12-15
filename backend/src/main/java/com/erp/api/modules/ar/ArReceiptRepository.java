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

public interface ArReceiptRepository extends JpaRepository<ArReceipt, Long> {
    Optional<ArReceipt> findByNumber(String number);
    List<ArReceipt> findByOperatingUnitIdInOrderByReceiptDateDescIdDesc(Collection<Long> ouIds);
    List<ArReceipt> findByOperatingUnitIdInAndStatus(Collection<Long> ouIds, ArReceiptStatus status);
    List<ArReceipt> findByCustomerIdAndStatus(long customerId, ArReceiptStatus status);
    List<ArReceipt> findByBankAccountIdAndStatusAndReceiptDateBetween(long bankAccountId, ArReceiptStatus status, LocalDate from, LocalDate to);
    List<ArReceipt> findByStatus(ArReceiptStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ArReceipt r WHERE r.id = :id")
    Optional<ArReceipt> lockById(@Param("id") long id);
}
