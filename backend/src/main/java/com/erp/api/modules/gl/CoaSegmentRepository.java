package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CoaSegmentRepository extends JpaRepository<CoaSegment, Long> {
    List<CoaSegment> findByCoaIdOrderBySegmentNumAsc(long coaId);
    boolean existsByCoaIdAndQualifier(long coaId, SegmentQualifier qualifier);
}
