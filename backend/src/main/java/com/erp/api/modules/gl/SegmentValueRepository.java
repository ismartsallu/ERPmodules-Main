package com.erp.api.modules.gl;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SegmentValueRepository extends JpaRepository<SegmentValue, Long> {
    List<SegmentValue> findBySegmentIdOrderByValueAsc(long segmentId);
    List<SegmentValue> findBySegmentIdInAndValueIn(Collection<Long> segmentIds, Collection<String> values);
    Optional<SegmentValue> findBySegmentIdAndValue(long segmentId, String value);
    boolean existsByParentId(long parentId);
}
