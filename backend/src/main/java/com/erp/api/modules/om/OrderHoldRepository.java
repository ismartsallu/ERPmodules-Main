package com.erp.api.modules.om;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OrderHoldRepository extends JpaRepository<OrderHold, Long> {
    List<OrderHold> findBySalesOrderIdOrderByIdAsc(long salesOrderId);
    boolean existsBySalesOrderIdAndStatus(long salesOrderId, OrderHoldStatus status);
    List<OrderHold> findBySalesOrderIdAndStatus(long salesOrderId, OrderHoldStatus status);
}
