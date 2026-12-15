package com.erp.api.modules.ap;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ApPaymentRepository extends JpaRepository<ApPayment, Long> {
    Optional<ApPayment> findByNumber(String number);
    List<ApPayment> findByBatchIdOrderByIdAsc(long batchId);
    int countByBatchId(long batchId);
    List<ApPayment> findByBankAccountId(long bankAccountId);
    List<ApPayment> findByBankAccountIdInAndStatus(Collection<Long> bankAccountIds, ApPaymentDocStatus status);
    List<ApPayment> findByOperatingUnitIdInOrderByPaymentDateDescIdDesc(Collection<Long> ouIds);
    List<ApPayment> findBySupplierIdAndOperatingUnitIdInOrderByPaymentDateDescIdDesc(long supplierId, Collection<Long> ouIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ApPayment p WHERE p.id = :id")
    Optional<ApPayment> lockById(@Param("id") long id);
}
