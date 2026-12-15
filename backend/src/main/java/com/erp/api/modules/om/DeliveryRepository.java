package com.erp.api.modules.om;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DeliveryRepository extends JpaRepository<Delivery, Long> {
    Optional<Delivery> findByNumber(String number);
    List<Delivery> findBySalesOrderIdAndIsReturnFalseOrderByIdAsc(long salesOrderId);
    List<Delivery> findBySalesOrderIdAndIsReturnTrueOrderByIdAsc(long salesOrderId);
    List<Delivery> findByStatusAndIsReturnFalseAndArTransactionIdIsNullOrderByIdAsc(DeliveryStatus status);
}
