package com.erp.api.modules.ar;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface DunningLetterRepository extends JpaRepository<DunningLetter, Long> {
    List<DunningLetter> findByRunId(long runId);
    List<DunningLetter> findByRunIdIn(Collection<Long> runIds);
    List<DunningLetter> findByRunIdAndStatus(long runId, DunningLetterStatus status);
    List<DunningLetter> findByCustomerIdOrderByIdDesc(long customerId);
}
