package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface MoveOrderLineRepository extends JpaRepository<MoveOrderLine, Long> {
    List<MoveOrderLine> findByMoveOrderIdOrderByLineNumberAsc(long moveOrderId);
    List<MoveOrderLine> findByMoveOrderId(long moveOrderId);
    List<MoveOrderLine> findByMoveOrderIdIn(Collection<Long> moveOrderIds);
}
