package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface PoLineRepository extends JpaRepository<PoLine, Long> {
    List<PoLine> findByPoIdOrderByLineNumberAsc(long poId);
    List<PoLine> findByPoIdInOrderByPoIdAscLineNumberAsc(Collection<Long> poIds);
    List<PoLine> findByItemIdOrderByIdDesc(long itemId);
    List<PoLine> findByBlanketLineId(long blanketLineId);
}
