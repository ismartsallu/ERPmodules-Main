package com.erp.api.modules.po;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface RequisitionLineRepository extends JpaRepository<RequisitionLine, Long> {
    List<RequisitionLine> findByRequisitionIdOrderByLineNumberAsc(long requisitionId);
    List<RequisitionLine> findByRequisitionIdIn(Collection<Long> requisitionIds);
    List<RequisitionLine> findByIdIn(Collection<Long> ids);
    List<RequisitionLine> findByStatus(RequisitionLineStatus status);
}
