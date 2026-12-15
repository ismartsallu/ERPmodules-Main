package com.erp.api.modules.hr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface PayrollResultLineRepository extends JpaRepository<PayrollResultLine, Long> {
    List<PayrollResultLine> findByResultIdOrderBySeqAsc(long resultId);
    List<PayrollResultLine> findByResultIdInOrderBySeqAsc(Collection<Long> resultIds);
    void deleteByResultIdIn(Collection<Long> resultIds);
}
