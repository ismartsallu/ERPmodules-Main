package com.erp.api.modules.om;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, Long> {
    Optional<SalesOrder> findByNumber(String number);
    Optional<SalesOrder> findByQuoteId(long quoteId);
    List<SalesOrder> findByCustomerIdOrderByIdDesc(long customerId);
    List<SalesOrder> findByStatusAndCategoryAndWarehouseIdOrderByBookedAtAsc(
            SalesOrderStatus status, OrderCategory category, long warehouseId);
}
