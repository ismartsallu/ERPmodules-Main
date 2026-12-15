package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface PoDistributionRepository extends JpaRepository<PoDistribution, Long> {
    List<PoDistribution> findByPoLineIdOrderByIdAsc(long poLineId);
    List<PoDistribution> findByPoLineIdInOrderByIdAsc(Collection<Long> poLineIds);
    List<PoDistribution> findByRequisitionLineIdIn(Collection<Long> requisitionLineIds);
}
