package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface MaterialTransactionRepository extends JpaRepository<MaterialTransaction, Long> {
    List<MaterialTransaction> findByShipmentNumberAndActionAndItemIdAndTransferOrgId(String shipmentNumber, TxnAction action, long itemId, long transferOrgId);
    List<MaterialTransaction> findByShipmentNumberAndActionAndItemIdAndOrgId(String shipmentNumber, TxnAction action, long itemId, long orgId);
    List<MaterialTransaction> findByShipmentNumberIsNotNullAndActionAndOrgIdOrShipmentNumberIsNotNullAndActionAndTransferOrgId(
            TxnAction action1, long orgId, TxnAction action2, long transferOrgId);
    List<MaterialTransaction> findByShipmentNumberInAndAction(Collection<String> shipmentNumbers, TxnAction action);
    List<MaterialTransaction> findByShipmentNumberIn(Collection<String> shipmentNumbers);
    List<MaterialTransaction> findByOrgIdAndItemIdOrderByTransactionDateAscIdAsc(long orgId, long itemId);
    List<MaterialTransaction> findByOrgIdAndTransactionDateGreaterThanEqualAndTransactionDateLessThanEqualOrderByTransactionDateDescIdDesc(
            long orgId, LocalDate from, LocalDate to);
    List<MaterialTransaction> findByOrgIdAndTransactionDateLessThanEqualOrderByTransactionDateAscIdAsc(long orgId, LocalDate asOf);
    List<MaterialTransaction> findByOrgIdInAndTransactionDateLessThanEqualOrderByTransactionDateAscIdAsc(Collection<Long> orgIds, LocalDate asOf);
    List<MaterialTransaction> findByOrgIdIn(Collection<Long> orgIds);
    List<MaterialTransaction> findByOrgId(long orgId);
    List<MaterialTransaction> findBySourceTypeAndSourceId(String sourceType, Long sourceId);
}
