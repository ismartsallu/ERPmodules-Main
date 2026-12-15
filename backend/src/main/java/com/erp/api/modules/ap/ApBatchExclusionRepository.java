package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApBatchExclusionRepository extends JpaRepository<ApBatchExclusion, Long> {
    List<ApBatchExclusion> findByBatchIdOrderByIdAsc(long batchId);
}
