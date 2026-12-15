package com.erp.api.modules.ap;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApReceiptImportResultRepository extends JpaRepository<ApReceiptImportResult, Long> {
    List<ApReceiptImportResult> findByRunIdOrderByIdAsc(long runId);
    boolean existsByRunIdAndOperatingUnitIdIn(long runId, List<Long> operatingUnitIds);
}
