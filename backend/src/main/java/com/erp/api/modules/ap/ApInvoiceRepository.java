package com.erp.api.modules.ap;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ApInvoiceRepository extends JpaRepository<ApInvoice, Long> {
    Optional<ApInvoice> findByNumber(String number);
    boolean existsBySupplierIdAndSupplierInvoiceNumberAndStatusNot(long supplierId, String supplierInvoiceNumber, ApInvoiceStatus status);
    boolean existsBySupplierIdAndSupplierInvoiceNumberAndStatusNotAndIdNot(long supplierId, String supplierInvoiceNumber, ApInvoiceStatus status, long id);
    boolean existsBySourceReceivingTxnIdAndStatusNot(long txnId, ApInvoiceStatus status);
    List<ApInvoice> findByOperatingUnitIdInAndStatus(Collection<Long> ouIds, ApInvoiceStatus status);
    List<ApInvoice> findBySupplierIdAndSupplierInvoiceNumberStartingWith(long supplierId, String prefix);
    List<ApInvoice> findByLedgerIdAndStatusAndGlDateLessThanEqual(long ledgerId, ApInvoiceStatus status, LocalDate endDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM ApInvoice i WHERE i.id IN :ids ORDER BY i.id ASC")
    List<ApInvoice> lockByIdIn(@Param("ids") Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM ApInvoice i WHERE i.id = :id")
    Optional<ApInvoice> lockById(@Param("id") long id);
}
