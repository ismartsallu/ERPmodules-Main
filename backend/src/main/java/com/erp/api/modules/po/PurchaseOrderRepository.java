package com.erp.api.modules.po;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {
    Optional<PurchaseOrder> findByNumber(String number);
    List<PurchaseOrder> findByBlanketIdOrderByIdAsc(long blanketId);
    List<PurchaseOrder> findBySupplierIdAndTypeAndStatus(long supplierId, PoType type, PoStatus status);
    List<PurchaseOrder> findByStatusAndType(PoStatus status, PoType type);
    List<PurchaseOrder> findByStatusIn(Collection<PoStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PurchaseOrder p where p.id = :id")
    Optional<PurchaseOrder> lockById(@Param("id") long id);
}
