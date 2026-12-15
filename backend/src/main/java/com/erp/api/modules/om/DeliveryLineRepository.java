package com.erp.api.modules.om;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface DeliveryLineRepository extends JpaRepository<DeliveryLine, Long> {
    List<DeliveryLine> findByDeliveryIdOrderByIdAsc(long deliveryId);
    List<DeliveryLine> findByDeliveryIdIn(Collection<Long> ids);
    List<DeliveryLine> findBySalesOrderLineIdIn(Collection<Long> ids);
}
