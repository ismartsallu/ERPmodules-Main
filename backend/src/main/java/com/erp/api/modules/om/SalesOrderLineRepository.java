package com.erp.api.modules.om;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface SalesOrderLineRepository extends JpaRepository<SalesOrderLine, Long> {
    List<SalesOrderLine> findBySalesOrderIdOrderByLineNumberAsc(long salesOrderId);
    List<SalesOrderLine> findBySalesOrderIdIn(Collection<Long> ids);
    List<SalesOrderLine> findByStatusIn(Collection<SalesLineStatus> statuses);
    List<SalesOrderLine> findByReturnOfLineIdIn(Collection<Long> ids);
}
