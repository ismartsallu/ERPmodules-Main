package com.erp.api.modules.inv;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface MoveOrderAllocationRepository extends JpaRepository<MoveOrderAllocation, Long> {
    List<MoveOrderAllocation> findByLineIdOrderByIdAsc(long lineId);
    List<MoveOrderAllocation> findByLineIdInOrderByIdAsc(Collection<Long> lineIds);
}
